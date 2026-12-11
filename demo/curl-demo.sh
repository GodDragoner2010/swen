#!/usr/bin/env bash
# End-to-end curl demonstration for the Media Ratings Platform.
#
#   BASE_URL=http://localhost:8080/api ./demo/curl-demo.sh
#
# The script registers two fresh users on every run, then exercises the API in
# the order required by the business rules and prints every response. It needs
# bash, curl and python3 (used only for pretty-printing and reading ids).
set -euo pipefail

BASE_URL="${BASE_URL:-http://localhost:8080/api}"
SUFFIX="$(date +%s)"
ALICE="alice${SUFFIX}"
BOB="bob${SUFFIX}"
PASSWORD="secret123"
INCEPTION_TITLE="Inception ${SUFFIX}"
ARRIVAL_TITLE="Arrival ${SUFFIX}"
OFFICE_TITLE="The Office ${SUFFIX}"

say() { printf '\n=== %s ===\n' "$*"; }
jget() { python3 -c "import json,sys; d=json.load(sys.stdin); print(d$1)"; }
pretty() { python3 -m json.tool; }
status() { curl -sS -o /dev/null -w '%{http_code}' "$@"; }

say "Health"
curl -sS "$BASE_URL/health"; echo

say "Register two users (${ALICE}, ${BOB})"
curl -sS -X POST "$BASE_URL/users/register" -H 'Content-Type: application/json' \
  -d "{\"username\":\"${ALICE}\",\"password\":\"${PASSWORD}\"}" | pretty
curl -sS -X POST "$BASE_URL/users/register" -H 'Content-Type: application/json' \
  -d "{\"username\":\"${BOB}\",\"password\":\"${PASSWORD}\"}" | pretty

say "Log in and capture Bearer tokens"
ALICE_LOGIN=$(curl -sS -X POST "$BASE_URL/users/login" -H 'Content-Type: application/json' \
  -d "{\"username\":\"${ALICE}\",\"password\":\"${PASSWORD}\"}")
BOB_LOGIN=$(curl -sS -X POST "$BASE_URL/users/login" -H 'Content-Type: application/json' \
  -d "{\"username\":\"${BOB}\",\"password\":\"${PASSWORD}\"}")
ALICE_TOKEN=$(printf '%s' "$ALICE_LOGIN" | jget '["token"]')
BOB_TOKEN=$(printf '%s' "$BOB_LOGIN" | jget '["token"]')
ALICE_ID=$(printf '%s' "$ALICE_LOGIN" | jget '["userId"]')
BOB_ID=$(printf '%s' "$BOB_LOGIN" | jget '["userId"]')
printf '%s' "$ALICE_LOGIN" | pretty
echo "Alice token: ${ALICE_TOKEN:0:12}...  Bob token: ${BOB_TOKEN:0:12}..."

say "Alice creates a movie"
INCEPTION=$(curl -sS -X POST "$BASE_URL/media" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" -H 'Content-Type: application/json' \
  -d "{\"title\":\"${INCEPTION_TITLE}\",\"description\":\"A thief steals dreams\",\"mediaType\":\"movie\",\"releaseYear\":2010,\"genres\":[\"sci-fi\",\"thriller\"],\"ageRestriction\":12}")
echo "$INCEPTION" | pretty
INCEPTION_ID=$(printf '%s' "$INCEPTION" | jget '["id"]')

say "Bob creates two media entries"
ARRIVAL=$(curl -sS -X POST "$BASE_URL/media" \
  -H "Authorization: Bearer ${BOB_TOKEN}" -H 'Content-Type: application/json' \
  -d "{\"title\":\"${ARRIVAL_TITLE}\",\"description\":\"A linguist meets aliens\",\"mediaType\":\"movie\",\"releaseYear\":2016,\"genres\":[\"sci-fi\",\"drama\"],\"ageRestriction\":12}")
echo "$ARRIVAL" | pretty
ARRIVAL_ID=$(printf '%s' "$ARRIVAL" | jget '["id"]')
curl -sS -X POST "$BASE_URL/media" \
  -H "Authorization: Bearer ${BOB_TOKEN}" -H 'Content-Type: application/json' \
  -d "{\"title\":\"${OFFICE_TITLE}\",\"description\":\"Workplace comedy\",\"mediaType\":\"series\",\"releaseYear\":2005,\"genres\":[\"comedy\"],\"ageRestriction\":6}" | pretty

say "Alice rates Inception 5 stars with a comment (created unconfirmed)"
RATING=$(curl -sS -X POST "$BASE_URL/media/${INCEPTION_ID}/rate" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" -H 'Content-Type: application/json' \
  -d '{"stars":5,"comment":"Amazing movie!"}')
echo "$RATING" | pretty
RATING_ID=$(printf '%s' "$RATING" | jget '["id"]')

say "The author sees her own unconfirmed comment in the rating history"
curl -sS "$BASE_URL/users/${ALICE_ID}/ratings" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Another user sees the same comment as null until it is confirmed"
curl -sS "$BASE_URL/users/${ALICE_ID}/ratings" \
  -H "Authorization: Bearer ${BOB_TOKEN}" | pretty

say "Alice confirms her comment"
curl -sS -X POST "$BASE_URL/ratings/${RATING_ID}/confirm" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Bob rates Inception and likes Alice's rating"
BOB_RATING=$(curl -sS -X POST "$BASE_URL/media/${INCEPTION_ID}/rate" \
  -H "Authorization: Bearer ${BOB_TOKEN}" -H 'Content-Type: application/json' \
  -d '{"stars":4,"comment":"Solid"}')
echo "$BOB_RATING" | pretty
BOB_RATING_ID=$(printf '%s' "$BOB_RATING" | jget '["id"]')
curl -sS -X POST "$BASE_URL/ratings/${RATING_ID}/like" \
  -H "Authorization: Bearer ${BOB_TOKEN}" | pretty

say "A second like is rejected (409)"
echo "status=$(status -X POST "$BASE_URL/ratings/${RATING_ID}/like" -H "Authorization: Bearer ${BOB_TOKEN}")"

say "A second rating for the same media is rejected (409)"
echo "status=$(status -X POST "$BASE_URL/media/${INCEPTION_ID}/rate" -H "Authorization: Bearer ${ALICE_TOKEN}" -H 'Content-Type: application/json' -d '{"stars":3,"comment":"Again"}')"

say "Favorites: Alice marks Inception, Bob marks Arrival"
curl -sS -X POST "$BASE_URL/media/${INCEPTION_ID}/favorite" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty
curl -sS -X POST "$BASE_URL/media/${ARRIVAL_ID}/favorite" \
  -H "Authorization: Bearer ${BOB_TOKEN}" | pretty

say "Search and filter (partial title, genre, type, year, age, minimum rating, sort by score)"
curl -sS "$BASE_URL/media?title=incep&genre=sci-fi&mediaType=movie&releaseYear=2010&ageRestriction=12&rating=4&sortBy=score" | pretty

say "Media detail endpoint"
curl -sS "$BASE_URL/media/${INCEPTION_ID}" | pretty

say "Profile statistics"
curl -sS "$BASE_URL/users/${ALICE_ID}/profile" -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Rating history"
curl -sS "$BASE_URL/users/${ALICE_ID}/ratings" -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Favorites list"
curl -sS "$BASE_URL/users/${ALICE_ID}/favorites" -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Recommendations by genre"
curl -sS "$BASE_URL/users/${ALICE_ID}/recommendations?type=genre" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Recommendations by content"
curl -sS "$BASE_URL/users/${ALICE_ID}/recommendations?type=content" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Leaderboard (public)"
curl -sS "$BASE_URL/leaderboard" | pretty

say "Update profile"
curl -sS -X PUT "$BASE_URL/users/${ALICE_ID}/profile" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" -H 'Content-Type: application/json' \
  -d '{"email":"alice@example.com","favoriteGenre":"sci-fi"}' | pretty

say "Update rating comment (confirmation resets), then confirm again"
curl -sS -X PUT "$BASE_URL/ratings/${RATING_ID}" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" -H 'Content-Type: application/json' \
  -d '{"stars":5,"comment":"Amazing movie! Recommended."}' | pretty
curl -sS -X POST "$BASE_URL/ratings/${RATING_ID}/confirm" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" | pretty

say "Authorization checks"
echo "create media without token -> status=$(status -X POST "$BASE_URL/media" -H 'Content-Type: application/json' -d '{"title":"Nope","mediaType":"movie","releaseYear":2020,"genres":["drama"],"ageRestriction":12}')"
echo "Bob edits Alice's media -> status=$(status -X PUT "$BASE_URL/media/${INCEPTION_ID}" -H "Authorization: Bearer ${BOB_TOKEN}" -H 'Content-Type: application/json' -d "{\"title\":\"Hacked\",\"mediaType\":\"movie\",\"releaseYear\":2010,\"genres\":[\"drama\"],\"ageRestriction\":12}")"

say "Delete flow"
TEMP=$(curl -sS -X POST "$BASE_URL/media" \
  -H "Authorization: Bearer ${ALICE_TOKEN}" -H 'Content-Type: application/json' \
  -d '{"title":"Delete Me","description":"Temporary","mediaType":"game","releaseYear":2020,"genres":["puzzle"],"ageRestriction":6}')
TEMP_ID=$(printf '%s' "$TEMP" | jget '["id"]')
echo "delete media -> status=$(status -X DELETE "$BASE_URL/media/${TEMP_ID}" -H "Authorization: Bearer ${ALICE_TOKEN}")"
echo "get deleted media -> status=$(status "$BASE_URL/media/${TEMP_ID}")"
echo "unfavorite -> status=$(status -X DELETE "$BASE_URL/media/${INCEPTION_ID}/favorite" -H "Authorization: Bearer ${ALICE_TOKEN}")"
echo "delete Bob's rating -> status=$(status -X DELETE "$BASE_URL/ratings/${BOB_RATING_ID}" -H "Authorization: Bearer ${BOB_TOKEN}")"

say "Done"
