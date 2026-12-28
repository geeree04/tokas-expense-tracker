#!/usr/bin/env bash
# Stops real people's data from reaching this public repository.
#
#   check-private-data.sh staged          files about to be committed
#   check-private-data.sh range A..B      commits about to be pushed, messages included
#   check-private-data.sh tree            everything in the current commit
#
# Names and numbers that must never appear go in a private file outside the repository, one per
# line:  git config tokas.blocklist /path/to/blocklist.txt
set -euo pipefail

mode="${1:-tree}"
empty_tree="$(git hash-object -t tree /dev/null)"

case "$mode" in
    staged)
        files="$(git diff --cached --name-only --diff-filter=d)"
        text="$(git diff --cached --no-color --no-ext-diff | grep '^+' || true)"
        writers="$(git var GIT_AUTHOR_IDENT; git var GIT_COMMITTER_IDENT)"
        ;;
    range)
        # Left unquoted below on purpose: a range can be several words, such as "HEAD --not --remotes".
        range="${2:?a commit range is needed, for example main..HEAD}"
        files="$(git log --format= --name-only --diff-filter=d $range | sort -u)"
        text="$(git log -p --no-color --no-ext-diff --format='+%B' $range | grep -v '^-' || true)"
        writers="$(git log --format='%an <%ae>%n%cn <%ce>' $range)"
        ;;
    tree)
        files="$(git ls-tree -r --name-only HEAD)"
        text="$(git diff --no-color --no-ext-diff "$empty_tree" HEAD | grep '^+' || true)"
        writers=""
        ;;
    *)
        echo "Unknown mode: $mode" >&2
        exit 2
        ;;
esac

problems=0
report() {
    problems=1
    echo "BLOCKED: $1" >&2
}

# Statements, receipts, exports and databases never belong here. Pictures are allowed in docs/ only,
# apart from the app's own icon.
while IFS= read -r file; do
    [ -z "$file" ] && continue
    lower="$(printf '%s' "$file" | tr '[:upper:]' '[:lower:]')"
    case "$lower" in
        # The made-up phrases for the category model. Their text is still searched below.
        model/training/phrases.csv | model/training/validation.csv | model/training/test.csv | \
            model/src/test/resources/io/github/geeree04/tokas/model/expected.csv) ;;
        *.pdf | *.csv | *.xls | *.xlsx | *.db | *.sqlite | *.p12 | *.jks | *.keystore | *signing.properties | *.env | \
            *.pem | *.key | *.bak | *local.properties | *google-services.json | *client_secret*.json | *credentials*.json)
            report "$file has a type that can hold private data"
            ;;
        docs/* | desktop/src/main/resources/tokas.png) ;;
        *.jpg | *.jpeg | *.png | *.heic | *.webp)
            report "$file is a picture outside docs/"
            ;;
    esac
done <<< "$files"

# Every commit shows who wrote it, so a private address would be public there too.
emails="$(printf '%s\n' "$text" "$writers" \
    | grep -oiE '[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}' \
    | grep -viE '@(example\.(com|org)|users\.noreply\.github\.com|anthropic\.com)$' \
    | sort -u || true)"
if [ -n "$emails" ]; then
    report "an email address was added, in a file, a message or as the author of a commit"
fi

# Folders with a person's name in them, and keys that open an account.
if grep -qE '([A-Za-z]:\\+Users\\+|(^|[^A-Za-z0-9_.])/(home|Users)/)[A-Za-z0-9]' <<< "$text"; then
    report "a personal folder of a computer was added"
fi
if grep -qE -- '-----BEGIN [A-Z ]*PRIVATE KEY|AIza[0-9A-Za-z_-]{30}|GOCSP[X]-|gh[pousr]_[0-9A-Za-z]{30}|github_pat_[0-9A-Za-z]' <<< "$text"; then
    report "a secret key was added"
fi

blocklist="$(git config --get tokas.blocklist || true)"
if [ -n "$blocklist" ]; then
    if [ ! -r "$blocklist" ]; then
        report "the blocklist cannot be read, so nothing was checked against it"
    else
        while IFS= read -r word || [ -n "$word" ]; do
            word="${word%$'\r'}"
            case "$word" in '' | '#'*) continue ;; esac
            # The word itself is not printed, so it cannot leak into a log.
            if grep -qiF -- "$word" <<< "$text"$'\n'"$files"$'\n'"$writers"; then
                report "a word from the private blocklist was found"
            fi
        done < "$blocklist"
    fi
fi

if [ "$problems" -ne 0 ]; then
    exit 1
fi
echo "No private data found ($mode)."
