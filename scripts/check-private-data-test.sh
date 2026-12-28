#!/usr/bin/env bash
# Tests the guard in a throwaway repository, with made-up data.
set -euo pipefail

check="$(cd "$(dirname "$0")" && pwd)/check-private-data.sh"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cd "$work"
git init -q repo && cd repo
git config user.name Test && git config user.email test@example.com
git commit -q --allow-empty -m start
printf 'Zanfan Boutik\n54321.99\n' > "$work/blocklist.txt"
git config tokas.blocklist "$work/blocklist.txt"

passed=0
expect() { # expect <allowed|blocked> <name> <mode> [range]
    local wanted="$1" name="$2" result=allowed
    shift 2
    "$check" "$@" > "$work/out" 2>&1 || result=blocked
    if [ "$result" != "$wanted" ]; then
        echo "FAILED: $name should be $wanted" >&2
        cat "$work/out" >&2
        exit 1
    fi
    if grep -qi 'zanfan' "$work/out"; then
        echo "FAILED: $name printed the private word" >&2
        exit 1
    fi
    passed=$((passed + 1))
}
try() { # try <allowed|blocked> <file> <content>
    mkdir -p "$(dirname "$2")"
    printf '%s\n' "$3" > "$2"
    git add -A
    expect "$1" "$2" staged
    git rm -rqf --cached . && rm -f "$2"
}

try allowed notes.md 'Bus, Rs 40'
try allowed docs/home.png picture
try blocked home.png picture
try allowed desktop/src/main/resources/tokas.png picture
try blocked desktop/src/main/resources/receipt.png picture
try blocked statement.PDF text
try blocked entries.csv text
try allowed model/training/test.csv text
try blocked model/training/entries.csv text
try blocked model/training/test.csv 'zanfan boutik'
try blocked Notes.java '// paid at zanfan boutik'
try blocked Test.java 'rupees(54321.99)'
# Put together here so that the guard does not stop its own test.
try blocked contact.md "someone@""somewhere.mu"
try allowed contact.md 'someone@example.com'
try blocked paths.md 'Open C:\Users\''someone\ToKas'
try blocked paths.md 'Open /home''/someone/tokas'
try allowed paths.md 'screens/home/HomeScreen.kt'
try allowed paths.md 'Open %LOCALAPPDATA%\ToKas'
try blocked google-services.json '{}'
try blocked app/client_secret_1.json '{}'
try blocked key.txt '-----BEGIN ''PRIVATE KEY-----'
try blocked Drive.java "AI""za$(printf 'x%.0s' {1..35})"

git -c user.email="someone@""somewhere.mu" commit -q --allow-empty -m 'A bus ticket'
expect blocked 'the address of the author' range 'HEAD~1..HEAD'
git reset -q --hard HEAD~1

git commit -q --allow-empty -m 'Paid at Zanfan Boutik'
expect blocked 'a commit message' range 'HEAD~1..HEAD'
git reset -q --hard HEAD~1

# Removed again in a later commit, but still readable in the history.
echo 54321.99 > a.txt && git add a.txt && git commit -qm add
git rm -q a.txt && git commit -qm remove
expect blocked 'data deleted later' range 'HEAD~2..HEAD'
expect allowed 'the files as they are now' tree

git config tokas.blocklist "$work/missing.txt"
expect blocked 'a missing blocklist' tree

echo "$passed guard checks passed."
