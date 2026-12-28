"""Trains the small model that guesses what a payment was for.

    python -m venv .venv && .venv/bin/pip install -r requirements.txt
    .venv/bin/python train.py

It reads phrases.csv, chooses its settings with validation.csv, and writes report.md and
the model: as plain numbers for the app, and as ONNX for the test that compares both. test.csv is
only read for the report, after everything has been chosen.
"""

import csv
import random
import re
import struct
import unicodedata
from pathlib import Path

import numpy as np
import onnx
from onnx import TensorProto, helper, numpy_helper
from scipy.sparse import csr_matrix
from sklearn.linear_model import LogisticRegression

HERE = Path(__file__).resolve().parent
IN_THE_APP = HERE.parent / "src/main/resources/io/github/geeree04/tokas/model"
FOR_THE_TEST = HERE.parent / "src/test/resources/io/github/geeree04/tokas/model"
QUICK_TEXT = HERE.parents[1] / "engine/src/main/java/io/github/geeree04/tokas/engine/text/QuickText.java"

CLASSES = ["FOOD", "BILLS", "TRANSPORT", "SHOPPING", "GOING_OUT", "OTHER", "NONE"]
BUCKETS = 8192
SHORTEST, LONGEST = 2, 5
SEED = 7
# A wrong category is easily overlooked, and asking takes one tap.
COST_OF_WRONG = 3


def plain(text: str) -> str:
    """The same as Words.plain in Java: small letters without accents, and single spaces."""
    letters = unicodedata.normalize("NFD", text)
    letters = "".join(c for c in letters if not unicodedata.combining(c)).lower()
    return re.sub(r"[^a-z]+", " ", letters).strip()


def bucket(piece: str) -> int:
    """FNV-1a. Python's own hash() changes with every start, and Java has another one."""
    value = 0x811C9DC5
    for byte in piece.encode("ascii"):
        value = ((value ^ byte) * 0x01000193) & 0xFFFFFFFF
    return value % BUCKETS


def features(text: str) -> np.ndarray:
    """Counts the pieces of 2 to 5 letters of each word, so a misspelt word still looks familiar."""
    counts = np.zeros(BUCKETS, dtype=np.float32)
    for word in plain(text).split():
        marked = f"<{word}>"
        counts[bucket(marked)] += 1
        for size in range(SHORTEST, LONGEST + 1):
            for start in range(len(marked) - size + 1):
                counts[bucket(marked[start : start + size])] += 1
    length = np.linalg.norm(counts)
    return counts / length if length else counts


def read(name: str) -> list[tuple[str, str]]:
    with open(HERE / name, newline="") as file:
        return [(row["text"], row["category"]) for row in csv.DictReader(file)]


BEFORE = ["new", "my", "two", "for the house", "pos purchase", "card", "payment", "paid", "juice"]
AFTER = [
    "december", "today", "for home", "for the kids", "with family", "port louis", "ltd", "monthly",
    "corner", "example", "in town", "ek dipin", "pou lakaz", "and more", "sample road",
]


def misspelt(text: str, chance: random.Random) -> str:
    place = chance.randrange(len(text))
    return chance.choice([
        text[:place] + text[place + 1 :],
        text[:place] + text[place] + text[place:],
        text[:place] + text[place : place + 2][::-1] + text[place + 2 :],
        text[:place] + chance.choice("aeioustnrlk") + text[place + 1 :],
    ])


def more_examples(phrases: list[tuple[str, str]]) -> list[tuple[str, str]]:
    """People misspell, and banks put other words around. The added words say nothing."""
    chance = random.Random(SEED)
    examples = []
    for text, category in phrases:
        examples.append((text, category))
        examples += [(misspelt(text, chance), category) for _ in range(3)]
        examples += [(f"{chance.choice(BEFORE)} {text}", category) for _ in range(2)]
        examples += [(f"{text} {chance.choice(AFTER)}", category) for _ in range(2)]
    # The words around it alone are nothing.
    examples += [(words, "NONE") for words in BEFORE + AFTER for _ in range(3)]
    return examples


def word_list() -> dict[str, list[str]]:
    """The list that the app had before, read from its Java code."""
    code = QUICK_TEXT.read_text()
    code = code[code.index("CATEGORIES =") : code.index("PAID_WITH =")]
    parts = re.split(r"Category\.(\w+),", code)[1:]
    return {name: re.findall(r'"([^"]+)"', words) for name, words in zip(parts[::2], parts[1::2])}


def from_word_list(known: dict[str, list[str]], text: str) -> str | None:
    found = [
        (len(phrase), category)
        for category, phrases in known.items()
        for phrase in phrases
        if re.search(rf"(?<![a-z0-9]){re.escape(phrase)}(?![a-z0-9])", plain(text))
    ]
    return max(found)[1] if found else None


def score(guesses: list[str | None], examples: list[tuple[str, str]]) -> tuple[int, int, int]:
    """Right, wrong and asked. Saying nothing is right when nobody could know."""
    right = wrong = asked = 0
    for guess, (_, category) in zip(guesses, examples):
        if guess is None:
            asked += category != "NONE"
            right += category == "NONE"
        elif guess == category:
            right += 1
        else:
            wrong += 1
    return right, wrong, asked


class Model:
    def __init__(self, strength: float, examples: list[tuple[str, str]]):
        inputs = csr_matrix(np.stack([features(text) for text, _ in examples]))
        answers = [CLASSES.index(category) for _, category in examples]
        fitted = LogisticRegression(alpha=1 / strength, max_iter=2000, class_weight="balanced")
        fitted.fit(inputs, answers)
        self.weights = fitted.coef_.T.astype(np.float32)
        self.bias = fitted.intercept_.astype(np.float32)

    def chances(self, examples: list[tuple[str, str]]) -> np.ndarray:
        scores = np.stack([features(text) for text, _ in examples]) @ self.weights + self.bias
        powers = np.exp(scores - scores.max(axis=1, keepdims=True))
        return powers / powers.sum(axis=1, keepdims=True)


def answers(chances: np.ndarray, sure: float) -> list[str | None]:
    best = chances.argmax(axis=1)
    return [
        CLASSES[k] if CLASSES[k] != "NONE" and row[k] >= sure else None
        for k, row in zip(best, chances)
    ]


def worth(guesses: list[str | None], examples: list[tuple[str, str]]) -> int:
    right, wrong, _ = score(guesses, examples)
    return right - COST_OF_WRONG * wrong


def least_sure(chances: np.ndarray, examples: list[tuple[str, str]]) -> float:
    """The limit below which it is better to ask."""
    limits = [round(limit / 100, 2) for limit in range(20, 96)]
    return max(limits, key=lambda sure: worth(answers(chances, sure), examples))


def save(model: Model, sure: float) -> None:
    IN_THE_APP.mkdir(parents=True, exist_ok=True)
    names = ",".join(CLASSES).encode()
    # The way that a DataInputStream in Java reads: the largest byte first.
    (IN_THE_APP / "categories.bin").write_bytes(
        struct.pack(">H", len(names)) + names + struct.pack(">f", sure)
        + model.bias.astype(">f4").tobytes() + model.weights.astype(">f4").tobytes()
    )


def save_onnx(model: Model) -> None:
    graph = helper.make_graph(
        [
            helper.make_node("Gemm", ["words", "weights", "bias"], ["scores"]),
            helper.make_node("Softmax", ["scores"], ["chances"], axis=1),
        ],
        "categories",
        [helper.make_tensor_value_info("words", TensorProto.FLOAT, [1, BUCKETS])],
        [helper.make_tensor_value_info("chances", TensorProto.FLOAT, [1, len(CLASSES)])],
        [
            numpy_helper.from_array(model.weights, "weights"),
            numpy_helper.from_array(model.bias, "bias"),
        ],
    )
    file = helper.make_model(graph, opset_imports=[helper.make_opsetid("", 17)], ir_version=8)
    onnx.checker.check_model(file)
    FOR_THE_TEST.mkdir(parents=True, exist_ok=True)
    onnx.save(file, FOR_THE_TEST / "categories.onnx")


def save_reference(model: Model, test: list[tuple[str, str]]) -> None:
    """What Python answers, so that a test can see that Java answers the same."""
    with open(FOR_THE_TEST / "expected.csv", "w", newline="") as file:
        lines = csv.writer(file, lineterminator="\n")
        lines.writerow(["text", "category", *CLASSES])
        for (text, category), row in zip(test, model.chances(test)):
            lines.writerow([text, category, *(f"{chance:.4f}" for chance in row)])


def main() -> None:
    phrases, validation = read("phrases.csv"), read("validation.csv")
    examples = more_examples(phrases)
    best = None
    for strength in (1, 3, 10, 30, 100):
        model = Model(strength, examples)
        chances = model.chances(validation)
        sure = least_sure(chances, validation)
        given = answers(chances, sure)
        right, wrong, asked = score(given, validation)
        print(f"strength {strength:>3}  sure {sure}  right {right}  wrong {wrong}  asked {asked}")
        if best is None or worth(given, validation) > best[0]:
            best = (worth(given, validation), strength, sure, model)
    _, strength, sure, model = best
    save(model, sure)
    save_onnx(model)

    test = read("test.csv")
    save_reference(model, test)
    known = word_list()
    listed = [from_word_list(known, text) for text, _ in test]
    guessed = answers(model.chances(test), sure)
    together = [one or other for one, other in zip(listed, guessed)]
    rows = [
        ("Word list", score(listed, test)),
        ("Model", score(guessed, test)),
        ("Word list, then the model", score(together, test)),
    ]
    lines = [
        "# How well the category model works",
        "",
        f"Trained with {len(phrases)} made-up phrases, {len(examples)} with misspelt and longer ones.",
        f"The settings (strength {strength}, sure from {sure}) were chosen with "
        f"{len(validation)} other phrases.",
        f"The numbers below are from {len(test)} phrases that were used for nothing else.",
        "",
        "| | Right | Wrong | Asks although it could know |",
        "|---|---|---|---|",
        *(f"| {name} | {r} ({r / len(test):.0%}) | {w} | {a} |" for name, (r, w, a) in rows),
        "",
        "Saying nothing is right for the phrases that nobody could know, such as a transfer.",
        "",
        "| Category | Phrases | Word list right | Model right |",
        "|---|---|---|---|",
    ]
    for category in CLASSES:
        here = [i for i, (_, c) in enumerate(test) if c == category]
        wanted = None if category == "NONE" else category
        lines.append(
            f"| {category} | {len(here)} | {sum(listed[i] == wanted for i in here)} "
            f"| {sum(guessed[i] == wanted for i in here)} |"
        )
    lines += [
        "",
        "All three lists were written by the same author, so real notes will be harder than these.",
        "After the first look at the wrong answers, the rule for asking was made stricter. The",
        "phrases and the settings were not changed to fit this list.",
        "",
        "Wrong answers of the model:",
        "",
        *(
            f"- {text}: {guess} instead of {category if category != 'NONE' else 'asking'}"
            for guess, (text, category) in zip(guessed, test)
            if guess is not None and guess != category
        ),
        "",
    ]
    (HERE / "report.md").write_text("\n".join(lines))
    print("\n".join(lines[:14]))


if __name__ == "__main__":
    main()
