#!/bin/sh
# Writes the notes of a release: what changed for servers since the release before it, taken from the commit
# subjects. GitHub's own notes list pull requests, and most changes here have none.
#
#   .github/release-notes.sh <tag or commit> <repository URL>
set -eu

tag=$1
repository=$2

if ! previous=$(git describe --tags --abbrev=0 --match 'v*' "$tag^" 2>/dev/null); then
    echo "The first release."
    exit 0
fi

# Subjects are Conventional Commits. Only features, fixes and speed-ups matter to someone running a server;
# tests, docs, refactors and the like are left to the full changelog.
git log --no-merges --reverse --format='%h%x09%s' "$previous..$tag" | awk -F '\t' '
    match($2, /^[a-z]+(\([^)]*\))?!?: /) {
        prefix = substr($2, 1, RLENGTH)
        text = substr($2, RLENGTH + 1)
        type = prefix
        sub(/[(!:].*/, "", type)
        line = "- " toupper(substr(text, 1, 1)) substr(text, 2) " (" $1 ")\n"
        if (prefix ~ /!: $/) breaking = breaking line
        else if (type == "feat") added = added line
        else if (type == "fix") fixed = fixed line
        else if (type == "perf") faster = faster line
    }
    END {
        if (breaking) printf "### Breaking changes\n\n%s\n", breaking
        if (added) printf "### New\n\n%s\n", added
        if (fixed) printf "### Fixed\n\n%s\n", fixed
        if (faster) printf "### Faster\n\n%s\n", faster
        if (!(breaking added fixed faster)) print "Nothing that changes how the plugin behaves.\n"
    }'

printf '**Full changelog**: %s/compare/%s...%s\n' "$repository" "$previous" "$tag"
