import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from validate_dictionary import METADATA, validate_dictionary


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
    def test_future_version_can_change_editorial_counts(self):
        self.check(dict(METADATA, version=2, cards=[CARD]))

    def test_v1_content_cannot_be_reused(self):
        from validate_dictionary import ASSET
        deck = json.loads(ASSET.read_text())
        deck["cards"][0]["translation"] += " correction"
        with self.assertRaisesRegex(ValueError, "increase the version"):
            self.check(deck)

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
        for version in [0, -1, True, 2.0]:
            with self.assertRaisesRegex(ValueError, "positive integer"):
                self.check(dict(METADATA, version=version, cards=[CARD]))

    def check(self, deck, baseline=None):
        with TemporaryDirectory() as directory:
            path = Path(directory) / "deck.json"
            path.write_text(json.dumps(deck), encoding="utf-8")
            previous = None
            if baseline is not None:
                previous = Path(directory) / "previous.json"
                previous.write_text(json.dumps(baseline), encoding="utf-8")
            validate_dictionary(path, previous)
