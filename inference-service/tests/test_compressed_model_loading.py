"""Check bounded compressed-artifact loading and temporary-file cleanup."""

import gzip
import tempfile
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

from models.ehr_stanford_xgb import runner


class CompressedModelLoadingTest(unittest.TestCase):
    def load_compressed(self, fail=False):
        with tempfile.TemporaryDirectory() as temporary:
            source = Path(temporary) / "configured.ubj.gz"
            payload = b"model-contents" * 10000
            with gzip.open(source, "wb") as output:
                output.write(payload)
            observed = []

            def load_model(path):
                path = Path(path)
                observed.append(path)
                self.assertEqual(payload, path.read_bytes())
                if fail:
                    raise ValueError("Invalid model")

            classifier = Mock()
            classifier.load_model.side_effect = load_model
            preprocessor = Mock()
            preprocessor.is_available.return_value = False
            with patch.object(
                runner, "get_ehr_preprocessor", return_value=preprocessor
            ):
                with patch.object(runner.xgb, "XGBClassifier", return_value=classifier):
                    model = runner.EhrStanfordXgbRunner(temporary, source.name)
                    if fail:
                        with self.assertRaises(ValueError):
                            model.load()
                    else:
                        model.load()
            self.assertTrue(observed)
            self.assertTrue(all(not path.exists() for path in observed))

    def test_loads_by_path_and_removes_decompressed_file(self):
        self.load_compressed()

    def test_loading_failure_also_removes_decompressed_file(self):
        self.load_compressed(fail=True)

    def test_missing_registered_artifact_does_not_load_a_different_file(self):
        with tempfile.TemporaryDirectory() as temporary:
            (Path(temporary) / "model.ubj").write_bytes(b"other model")
            with patch.object(runner, "get_ehr_preprocessor"):
                model = runner.EhrStanfordXgbRunner(temporary, "configured.ubj.gz")
                with self.assertRaises(FileNotFoundError):
                    model.load()
