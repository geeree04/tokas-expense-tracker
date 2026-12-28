"""Trains the small model that guesses what a payment was for.

    python -m venv .venv && .venv/bin/pip install -r requirements.txt
    .venv/bin/python train.py

It reads phrases.csv, chooses its settings with a fifth of it at a time, and writes report.md and
the model: as plain numbers for the app, and as ONNX for the test that compares both.

test.csv is read after everything has been chosen, to measure how good it is. The words in it that
phrases.csv lacks were kept out of there on purpose. The model in the app then learns from both
lists, with the same settings, because every word helps.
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
# "to" and "of" say nothing about a payment.
SHORTEST_WORD = 3
# In shorter words, one other letter makes another word.
SHORTEST_MISSPELT = 5
SEED = 7
# A wrong category is easily overlooked, and asking takes one tap.
COST_OF_WRONG = 3
# Only for the test that compares Java with Python: slips, short words and words nobody knows.
ODD_TEXTS = [
    "supermaket", "tehatre", "groceriess", "dril", "zzz qqq", "blorfing", "to of", "taxii",
    "bsu", "Électricité", "xylofonist", "petrl",
]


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


def vocabulary(phrases: list[tuple[str, str]]) -> list[str]:
    return sorted({
        word for text, _ in phrases for word in plain(text).split() if len(word) >= SHORTEST_WORD
    })


def one_slip_apart(one: str, other: str) -> bool:
    """One letter more, less or different, or two that changed places."""
    if len(one) > len(other):
        one, other = other, one
    if len(one) == len(other):
        places = [i for i in range(len(one)) if one[i] != other[i]]
        if len(places) == 2:
            first, second = places
            return second == first + 1 and one[first] == other[second] and one[second] == other[first]
        return len(places) <= 1
    return any(other[:i] + other[i + 1 :] == one for i in range(len(other)))


def has_known_word(known: set[str], text: str) -> bool:
    """Pieces of words look alike: a drill is not to drink. So one word must be known as a whole."""
    return any(
        word in known
        or (len(word) >= SHORTEST_MISSPELT and any(one_slip_apart(word, other) for other in known))
        for word in plain(text).split()
    )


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

    def learn_words(self, phrases: list[tuple[str, str]]) -> "Model":
        self.words = vocabulary(phrases)
        return self

    def chances(self, examples: list[tuple[str, str]]) -> np.ndarray:
        scores = np.stack([features(text) for text, _ in examples]) @ self.weights + self.bias
        powers = np.exp(scores - scores.max(axis=1, keepdims=True))
        return powers / powers.sum(axis=1, keepdims=True)


def answers(model: Model, sure: float, examples: list[tuple[str, str]]) -> list[str | None]:
    chances = model.chances(examples)
    known = set(model.words)
    return [
        CLASSES[k] if CLASSES[k] != "NONE" and row[k] >= sure and has_known_word(known, text) else None
        for k, row, (text, _) in zip(chances.argmax(axis=1), chances, examples)
    ]


def worth(result: tuple[int, int, int]) -> int:
    right, wrong, _ = result
    return right - COST_OF_WRONG * wrong


def in_turns(phrases: list[tuple[str, str]], strength: float) -> list[tuple[Model, list]]:
    """Five times, a fifth of the phrases is kept back for a model that learns from the others."""
    phrases = random.Random(SEED).sample(phrases, len(phrases))
    pairs = []
    for turn in range(5):
        others = [phrase for i, phrase in enumerate(phrases) if i % 5 != turn]
        model = Model(strength, more_examples(others)).learn_words(others)
        pairs.append((model, phrases[turn::5]))
    return pairs


def total(
    pairs: list[tuple[Model, list]], sure: float, known: dict[str, list[str]]
) -> tuple[int, int, int]:
    sums = (0, 0, 0)
    for model, kept_back in pairs:
        guesses = with_list(known, answers(model, sure, kept_back), kept_back)
        sums = tuple(map(sum, zip(sums, score(guesses, kept_back))))
    return sums


def with_list(
    known: dict[str, list[str]], guesses: list[str | None], examples: list[tuple[str, str]]
) -> list[str | None]:
    return [from_word_list(known, text) or guess for guess, (text, _) in zip(guesses, examples)]


def save(model: Model, sure: float) -> None:
    IN_THE_APP.mkdir(parents=True, exist_ok=True)
    names = ",".join(CLASSES).encode()
    # The way that a DataInputStream in Java reads: the largest byte first.
    (IN_THE_APP / "categories.bin").write_bytes(
        struct.pack(">H", len(names)) + names + struct.pack(">f", sure)
        + model.bias.astype(">f4").tobytes() + model.weights.astype(">f4").tobytes()
        + struct.pack(">I", len(model.words))
        + b"".join(struct.pack(">H", len(word)) + word.encode() for word in model.words)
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


def save_reference(model: Model, sure: float, texts: list[str]) -> None:
    """What Python answers, so that a test can see that Java answers the same."""
    with open(FOR_THE_TEST / "expected.csv", "w", newline="") as file:
        lines = csv.writer(file, lineterminator="\n")
        lines.writerow(["text", "guess", *CLASSES])
        examples = [(text, "") for text in texts]
        guesses = answers(model, sure, examples)
        for text, guess, row in zip(texts, guesses, model.chances(examples)):
            lines.writerow([text, guess or "NONE", *(f"{chance:.4f}" for chance in row)])


def main() -> None:
    phrases, test, known = read("phrases.csv"), read("test.csv"), word_list()
    best = None
    for strength in (1, 3, 10, 30):
        pairs = in_turns(phrases, strength)
        for sure in [limit / 20 for limit in range(8, 19)]:
            result = total(pairs, sure, known)
            if best is None or worth(result) > worth(best[0]):
                best = (result, strength, sure)
        print(f"strengths up to {strength}: {best}", flush=True)
    usual, strength, sure = best

    measured = Model(strength, more_examples(phrases)).learn_words(phrases)
    guessed = answers(measured, sure, test)
    listed = with_list(known, [None] * len(test), test)
    together = with_list(known, guessed, test)

    everything = phrases + test
    model = Model(strength, more_examples(everything)).learn_words(everything)
    save(model, sure)
    save_onnx(model)
    save_reference(model, sure, [text for text, _ in test] + ODD_TEXTS)

    def row(name: str, result: tuple[int, int, int], count: int) -> str:
        right, wrong, asked = result
        return (f"| {name} | {right} ({right / count:.0%}) | {wrong} ({wrong / count:.0%}) "
                f"| {asked} ({asked / count:.0%}) |")

    lines = [
        "# How well the category guess works",
        "",
        "Saying nothing is right for phrases that nobody could know, such as a transfer. All",
        "phrases are made up and by one author, so real notes can be harder.",
        "",
        "## With words that it never saw",
        "",
        f"Trained with {len(phrases)} phrases, and tried with {len(test)} new ones after everything was",
        "chosen. Most of their words were kept out of the training on purpose, so this is the hard case.",
        "",
        "| | Right | Wrong | Asks although it could know |",
        "|---|---|---|---|",
        row("Word list", score(listed, test), len(test)),
        row("Model", score(guessed, test), len(test)),
        row("Word list, then the model", score(together, test), len(test)),
        "",
        "## With the usual mix of words",
        "",
        f"The {len(phrases)} phrases for training, a fifth at a time: a model that learned from the other",
        "four fifths guesses them. Here more words were seen before in another phrase. The settings",
        f"(strength {strength}, sure from {sure}) are the best ones here, when a wrong guess costs as much",
        f"as {COST_OF_WRONG} right ones bring.",
        "",
        "| | Right | Wrong | Asks although it could know |",
        "|---|---|---|---|",
        row("Word list, then the model", usual, len(phrases)),
        "",
        "## What it gets wrong",
        "",
        "Among the new phrases:",
        "",
        *(
            f"- {text}: {guess} instead of {category if category != 'NONE' else 'asking'}"
            for guess, (text, category) in zip(together, test)
            if guess is not None and guess != category
        ),
        "",
    ]
    (HERE / "report.md").write_text("\n".join(lines))
    print("\n".join(lines))


if __name__ == "__main__":
    main()
