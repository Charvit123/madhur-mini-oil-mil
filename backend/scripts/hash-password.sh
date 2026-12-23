#!/usr/bin/env bash
# Prints a bcrypt hash ($2a$/$2b$) that Spring Security's BCryptPasswordEncoder accepts.
#
# Usage: ./hash-password.sh "your-new-password"
#
# Uses whichever of these is installed: python3 `bcrypt` (pip install bcrypt),
# or Apache `htpasswd`. (The old version used Python's `crypt` module, which was
# removed in Python 3.13 and can't produce bcrypt on most systems.)
#
# Easier alternative: log in to /admin, open Admins, and create a new SUPER_ADMIN
# with a password of your choice — the backend hashes it for you — then deactivate
# the seeded `admin` account.
set -euo pipefail
PASSWORD="${1:?Usage: hash-password.sh <password>}"

if python3 -c "import bcrypt" 2>/dev/null; then
  python3 -I -c 'import sys, bcrypt; print(bcrypt.hashpw(sys.argv[1].encode(), bcrypt.gensalt(10)).decode())' "$PASSWORD"
elif command -v htpasswd >/dev/null 2>&1; then
  htpasswd -bnBC 10 "" "$PASSWORD" | tr -d ':\n' | sed 's/^\$2y/\$2a/'; echo
else
  echo "Neither python3 'bcrypt' nor 'htpasswd' is available." >&2
  echo "Install one (pip install bcrypt) or create the admin through the Admins page instead." >&2
  exit 1
fi
