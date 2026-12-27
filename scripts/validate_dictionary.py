#!/usr/bin/env python3
"""Verify Decksy dictionary content and versioning with the Python standard library."""

import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
from uuid import UUID


ASSET = Path(__file__).resolve().parents[1] / "data/src/main/assets/decksy_everyday_english.json"
METADATA = {
    "schemaVersion": 1,
    "version": 1,
    "deckId": "decksy.everyday-english.en-ru",
    "name": "Everyday English",
    "sourceLanguage": "en-US",
    "targetLanguage": "ru-RU",
}
CARD_FIELDS = {"id", "term", "translation", "example", "highlight", "partOfSpeech", "level"}
EXPECTED_PARTS_OF_SPEECH = {"verb": 350, "noun": 303, "adjective": 197, "adverb": 100, "phrasal_verb": 50}
EXPECTED_LEVELS = {"A2": 150, "B1": 500, "B2": 350}
CARD_COUNT = 1_000
MAX_CONTENT_VERSION = 2_147_483_647


def distinct_object(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise ValueError(f"duplicate JSON key {key!r}")
        result[key] = value
    return result


def reject_constant(token):
    raise ValueError(f"invalid JSON constant {token!r}")


def validate_card(card, label):
    if not isinstance(card, dict):
        raise ValueError(f"{label}: expected a JSON object")
    missing = CARD_FIELDS - card.keys()
    extra = card.keys() - CARD_FIELDS - {"reverseHint"}
    if missing or extra:
        raise ValueError(f"{label}: missing fields {sorted(missing)}, unexpected fields {sorted(extra)}")
    for key, value in card.items():
        if not isinstance(value, str) or not value.strip():
            raise ValueError(f"{label}: {key} must be a non-empty string")

    try:
        card_id = UUID(card["id"])
    except ValueError as error:
        raise ValueError(f"{label}: invalid UUID {card['id']!r}") from error
    if str(card_id) != card["id"]:
        raise ValueError(f"{label}: UUID must use canonical lowercase spelling")

    example = card["example"]
    highlight = card["highlight"]
    if not 5 <= len(example.split()) <= 12:
        raise ValueError(f"{label}: example must have 5–12 words")
    start = example.find(highlight)
    if (
        start == -1
        or example.find(highlight, start + 1) != -1
        or highlight.casefold() != card["term"].casefold()
    ):
        raise ValueError(f"{label}: highlight must match the term and occur exactly once in the example")
    if card["partOfSpeech"] not in EXPECTED_PARTS_OF_SPEECH or card["level"] not in EXPECTED_LEVELS:
        raise ValueError(f"{label}: invalid classification")
    return card_id


def validate_dictionary(path, baseline=None):
    try:
        deck = json.loads(
            path.read_text(encoding="utf-8"),
            object_pairs_hook=distinct_object,
            parse_constant=reject_constant,
        )
    except json.JSONDecodeError as error:
        raise ValueError(f"invalid JSON: {error}") from error
    if not isinstance(deck, dict) or set(deck) != METADATA.keys() | {"cards"}:
        raise ValueError("unexpected dictionary fields")
    for key, expected in METADATA.items():
        if key == "version":
            if not valid_version(deck[key]):
                raise ValueError("version must be an integer from 1 to 2147483647")
            continue
        value = deck[key]
        if type(value) is not type(expected) or value != expected:
            raise ValueError(f"{key} must equal {expected!r}")

    cards = deck["cards"]
    if not isinstance(cards, list):
        raise ValueError("cards must be an array")
    ids = set()
    terms = set()
    for index, card in enumerate(cards, start=1):
        label = f"card {index}"
        card_id = validate_card(card, label)
        term = card["term"].strip().casefold()
        if card_id in ids:
            raise ValueError(f"{label}: duplicate UUID {card_id}")
        if term in terms:
            raise ValueError(f"{label}: duplicate term {card['term']!r}")
        ids.add(card_id)
        terms.add(term)

    if not cards:
        raise ValueError("cards must not be empty")
    if deck["version"] != 1:
        verify_version(deck, baseline)
        return
    if len(cards) != CARD_COUNT:
        raise ValueError(f"expected {CARD_COUNT} cards, found {len(cards)}")
    for field, expected in (("partOfSpeech", EXPECTED_PARTS_OF_SPEECH), ("level", EXPECTED_LEVELS)):
        actual = Counter(card[field] for card in cards)
        if actual != expected:
            raise ValueError(f"{field} distribution must be {expected}, found {dict(actual)}")

    verify_version(deck, baseline)


def content_digest(deck):
    canonical = json.dumps(deck, ensure_ascii=False, sort_keys=True, separators=(",", ":"))
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()


def valid_version(version):
    return type(version) is int and 1 <= version <= MAX_CONTENT_VERSION


def verify_version(deck, baseline):
    # The approved v1 content stays immutable, including IDs and learning order.
    approved = json.loads(Path(__file__).with_name("dictionary_versions.json").read_text())
    digest = content_digest(deck)
    expected = approved.get(str(deck["version"]))
    if expected is not None and digest != expected:
        raise ValueError("published content changed: increase the version")
    if baseline is not None:
        previous = json.loads(baseline.read_text(encoding="utf-8"))
        # A version Android cannot import cannot establish an installed-version floor.
        if not valid_version(previous["version"]):
            return
        if deck["version"] < previous["version"]:
            raise ValueError("content version must not decrease")
        if deck["version"] == previous["version"] and digest != content_digest(previous):
            raise ValueError("published content changed: increase the version")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("dictionary", nargs="?", type=Path, default=ASSET)
    parser.add_argument("--baseline", type=Path, help="Previously shipped dictionary from the base revision")
    args = parser.parse_args()
    try:
        validate_dictionary(args.dictionary, args.baseline)
    except (OSError, ValueError) as error:
        parser.exit(1, f"{args.dictionary}: {error}\n")
    print("Dictionary passed: valid content and version.")


if __name__ == "__main__":
    main()
