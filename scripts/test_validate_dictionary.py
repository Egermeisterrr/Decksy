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
