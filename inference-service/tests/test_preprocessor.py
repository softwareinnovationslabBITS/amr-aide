"""Check Clinical age encoding against the installed model contract."""

import unittest

from models.ehr_common.preprocessor import EhrPreprocessor


class ClinicalAgeEncodingTest(unittest.TestCase):
    def setUp(self):
        self.preprocessor = EhrPreprocessor()
        self.preprocessor._bundle = {"cat_cardinalities": {}}

    def test_age_bands_match_model_codes(self):
        expected = {
            "18-24 years": 0, "25-34 years": 1, "35-44 years": 2,
            "45-54 years": 3, "55-64 years": 4, "65-74 years": 5,
            "75-84 years": 6, "85-89 years": 7, "90+ years": 8,
        }
        for band, code in expected.items():
            with self.subTest(band=band):
                result = self.preprocessor.encode_categorical({"Age Group": band})
                self.assertEqual(result["age_enc"], code)

    def test_missing_or_unknown_age_uses_model_default(self):
        for values in ({}, {"Age Group": "Unknown"}, {"Age Group": None}):
            with self.subTest(values=values):
                self.assertEqual(self.preprocessor.encode_categorical(values)["age_enc"], 5)


if __name__ == "__main__":
    unittest.main()
