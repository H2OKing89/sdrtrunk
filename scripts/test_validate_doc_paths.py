import tempfile
import textwrap
import unittest
from pathlib import Path

from scripts.validate_doc_paths import collect_doc_paths


class ValidateDocPathsTest(unittest.TestCase):
    def test_collect_doc_paths_includes_test_java_backticks(self) -> None:
        with tempfile.TemporaryDirectory() as tmp_dir:
            doc_path = Path(tmp_dir) / "doc.md"
            doc_path.write_text(
                textwrap.dedent(
                    """
                    See `src/main/java/io/github/dsheirer/Foo.java` and
                    `src/test/java/io/github/dsheirer/FooTest.java`.
                    Also see [Bar](src/test/java/io/github/dsheirer/BarTest.java).
                    """
                ).strip(),
                encoding="utf-8",
            )

            self.assertEqual(
                [
                    "src/main/java/io/github/dsheirer/Foo.java",
                    "src/test/java/io/github/dsheirer/FooTest.java",
                    "src/test/java/io/github/dsheirer/BarTest.java",
                ],
                collect_doc_paths(doc_path),
            )


if __name__ == "__main__":
    unittest.main()