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
        ;;
    range)
        # Left unquoted below on purpose: a range can be several words, such as "HEAD --not --remotes".
        range="${2:?a commit range is needed, for example main..HEAD}"
        files="$(git log --format= --name-only --diff-filter=d $range | sort -u)"
        text="$(git log -p --no-color --no-ext-diff --format='+%B' $range | grep -v '^-' || true)"
        ;;
    tree)
        files="$(git ls-tree -r --name-only HEAD)"
        text="$(git diff --no-color --no-ext-diff "$empty_tree" HEAD | grep '^+' || true)"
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

# Statements, receipts, exports and databases never belong here. Pictures are allowed in docs/ only.
while IFS= read -r file; do
    [ -z "$file" ] && continue
    lower="$(printf '%s' "$file" | tr '[:upper:]' '[:lower:]')"
    case "$lower" in
        *.pdf | *.csv | *.xls | *.xlsx | *.db | *.sqlite | *.p12 | *.jks | *.keystore | *signing.properties | *.env)
            report "$file has a type that can hold private data"
            ;;
        docs/*) ;;
        *.jpg | *.jpeg | *.png | *.heic | *.webp)
            report "$file is a picture outside docs/"
            ;;
    esac
done <<< "$files"

emails="$(printf '%s\n' "$text" \
    | grep -oiE '[a-z0-9._%+-]+@[a-z0-9.-]+\.[a-z]{2,}' \
    | grep -viE '@(example\.(com|org)|users\.noreply\.github\.com|anthropic\.com)$' \
    | sort -u || true)"
if [ -n "$emails" ]; then
    report "an email address was added"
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
            if grep -qiF -- "$word" <<< "$text" || grep -qiF -- "$word" <<< "$files"; then
                report "a word from the private blocklist was found"
            fi
        done < "$blocklist"
    fi
fi

if [ "$problems" -ne 0 ]; then
    exit 1
fi
echo "No private data found ($mode)."
