"""Check that concurrent requests share a single model initialization."""

from concurrent.futures import ThreadPoolExecutor
import tempfile
import threading
import time
import unittest
from pathlib import Path
from unittest.mock import Mock, patch

from model_registry import ModelRegistry


class ModelRegistryLoadingTest(unittest.TestCase):
    def test_concurrent_requests_do_not_load_duplicate_model_copies(self):
        with tempfile.TemporaryDirectory() as temporary:
            registry = ModelRegistry(str(Path(temporary) / "state.json"))
            runner = Mock()
            runner.load.side_effect = lambda: time.sleep(0.05)
            ready = threading.Barrier(4)

            def request():
                ready.wait(timeout=5)
                return registry._get_or_load_runner("test-model")

            with patch.object(
                registry, "_create_runner", return_value=runner
            ) as create:
                with ThreadPoolExecutor(max_workers=4) as executor:
                    results = list(executor.map(lambda _: request(), range(4)))
            create.assert_called_once_with("test-model")
            runner.load.assert_called_once()
            self.assertTrue(all(result is runner for result in results))
