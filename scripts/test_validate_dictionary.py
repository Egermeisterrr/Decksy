import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from validate_dictionary import METADATA, valid_version, validate_dictionary, verify_version


CARD = {
    "id": "00000000-0000-4000-8000-000000000001",
    "term": "train",
    "translation": "поезд",
    "example": "The train leaves before noon today.",
    "highlight": "train",
    "partOfSpeech": "noun",
    "level": "A2",
}


class DictionaryValidationTest(unittest.TestCase):
    def assert_rejected(self, fixture, message):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "dictionary.json"
            path.write_text(fixture, encoding="utf-8")
            with self.assertRaisesRegex(ValueError, message):
                validate_dictionary(path)

    def test_invalid_json(self):
        self.assert_rejected('{"cards": [}', "invalid JSON")

    def test_duplicate_id(self):
        other = dict(CARD, term="bus", example="The bus leaves before noon today.", highlight="bus")
        self.assert_rejected(json.dumps(dict(METADATA, cards=[CARD, other])), "duplicate UUID")

    def test_missing_translation(self):
        card = CARD.copy()
        del card["translation"]
        self.assert_rejected(json.dumps(dict(METADATA, cards=[card])), "missing fields.*translation")

    def test_highlight_mismatch(self):
        card = dict(CARD, highlight="leaves")
        self.assert_rejected(json.dumps(dict(METADATA, cards=[card])), "highlight must match")

    def test_repeated_highlight(self):
        card = dict(CARD, example="The train passes another train today.")
        self.assert_rejected(json.dumps(dict(METADATA, cards=[card])), "occur exactly once")

    def test_duplicate_term_is_case_insensitive(self):
        other = dict(CARD, id="00000000-0000-4000-8000-000000000002", term="Train")
        self.assert_rejected(json.dumps(dict(METADATA, cards=[CARD, other])), "duplicate term")


class DictionaryVersionTest(unittest.TestCase):
    def test_optional_reverse_hint(self):
        self.check(dict(METADATA, version=2, cards=[dict(CARD, reverseHint="на вокзале")]))
        for hint in ["  ", 42, None]:
            with self.assertRaisesRegex(ValueError, "reverseHint"):
                self.check(dict(METADATA, version=2, cards=[dict(CARD, reverseHint=hint)]))

    def test_future_version_can_change_editorial_counts(self):
        self.check(dict(METADATA, version=2, cards=[CARD]))

    def test_v1_content_cannot_be_reused(self):
        # Test the published-content registry directly with a fixed v1 candidate.
        # Do not read ASSET: the live bundle may already be v2 or newer.
        deck = dict(METADATA, version=1, cards=[CARD])
        with self.assertRaisesRegex(ValueError, "increase the version"):
            verify_version(deck, None)

    def test_same_version_edit_and_downgrade_are_rejected(self):
        original = dict(METADATA, version=2, cards=[CARD])
        self.check(original, original)
        changed = dict(original, cards=[dict(CARD, translation="обновлено")])
        with self.assertRaisesRegex(ValueError, "increase the version"):
            self.check(changed, original)
        self.check(dict(changed, version=3), original)
        with self.assertRaisesRegex(ValueError, "must not decrease"):
            self.check(original, dict(original, version=3))

    def test_future_version_keeps_card_validation(self):
        with self.assertRaisesRegex(ValueError, "invalid classification"):
            self.check(dict(METADATA, version=2, cards=[dict(CARD, level="C9")]))
        for version in [0, -1, True, False, 2.0, "2", None, 2_147_483_648, 10**100]:
            with self.assertRaisesRegex(ValueError, "integer from 1 to 2147483647"):
                self.check(dict(METADATA, version=version, cards=[CARD]))

    def test_minimum_kotlin_int_content_version_is_valid(self):
        self.assertTrue(valid_version(1))
        self.assertFalse(valid_version(0))

    def test_maximum_kotlin_int_version_is_accepted(self):
        self.check(dict(METADATA, version=2_147_483_647, cards=[CARD]))

    def test_approved_v1_digest_remains_pinned(self):
        registry = json.loads(Path(__file__).with_name("dictionary_versions.json").read_text())
        self.assertEqual("823ec013d42385c0e30441e07b7b8593b8ebc73342813243b3edfcf01dc91613", registry["1"])

    def test_unreadable_baseline_does_not_block_runtime_compatible_repair(self):
        for version in [2_147_483_648, 10**100, 2.0, True, -1]:
            with self.subTest(version=version):
                self.check(dict(METADATA, version=2, cards=[CARD]),
                           dict(METADATA, version=version, cards=[CARD]))

    def check(self, deck, baseline=None):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "deck.json"
            path.write_text(json.dumps(deck), encoding="utf-8")
            previous = None
            if baseline is not None:
                previous = Path(directory) / "previous.json"
                previous.write_text(json.dumps(baseline), encoding="utf-8")
            validate_dictionary(path, previous)
