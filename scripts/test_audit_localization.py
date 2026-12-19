"""Run with python3 -m unittest discover -s scripts -p test_audit_localization.py."""
import pathlib
import tempfile
import unittest

import audit_localization as audit


class ResourceAuditTest(unittest.TestCase):
    def test_format_arguments_follow_android_positions_not_sentence_order(self):
        self.assertEqual(audit.format_signature("%1$s has %2$d items"),
                         audit.format_signature("已找到 %2$d 项：%1$s"))
        self.assertNotEqual(audit.format_signature("%1$d"), audit.format_signature("%1$s"))
        self.assertEqual(dict(audit.format_signature("100% done / %%")), {})

    def test_structural_validation_and_missing_translation(self):
        with tempfile.TemporaryDirectory() as temporary:
            root = pathlib.Path(temporary)
            app = root / "app/src/main"

            def write(path, contents):
                file = app / path
                file.parent.mkdir(parents=True, exist_ok=True)
                file.write_text(contents, encoding="utf-8")

            write("java/com/orqen/harness/ui/theme/AppLanguage.kt", 'ENGLISH("en", "English"), ARABIC("ar", "Arabic")')
            write("res/xml/locales_config.xml",
                  '<locale-config xmlns:android="http://schemas.android.com/apk/res/android">'
                  '<locale android:name="en"/><locale android:name="ar"/></locale-config>')
            write("res/values/base.xml",
                  '<resources><string name="number">%1$d</string><string name="welcome">Welcome</string>'
                  '<plurals name="files"><item quantity="one">%1$d file</item>'
                  '<item quantity="other">%1$d files</item></plurals>'
                  '<string-array name="choice"><item>One</item><item>Two</item></string-array></resources>')
            write("res/values-ar/ar.xml",
                  '<resources><string name="number">%1$s</string>'
                  '<plurals name="files"><item quantity="one">ملف واحد</item></plurals>'
                  '<string-array name="choice"><item>أحد</item></string-array></resources>')
            write("res/values-ar/dup.xml", '<resources><string name="number">%1$s</string></resources>')
            report = audit.inventory(root)
            self.assertIn("string:welcome", report["locales"]["ar"]["missing"])
            issues = report["structural_findings"]
            self.assertIn("placeholder mismatch: ar/number/string", issues)
            self.assertIn("duplicate: values-ar/string:number", issues)
            self.assertIn("invalid plurals: values-ar/files", issues)
            self.assertIn("array length mismatch: ar/choice", issues)

    def test_qualifiers_do_not_count_as_languages(self):
        self.assertEqual(("en", "v31"), audit.values_locale("values-v31"))
        self.assertEqual(("en", "car"), audit.values_locale("values-car"))
        self.assertEqual(("zh-CN", "night"), audit.values_locale("values-zh-rCN-night"))
        self.assertEqual(("zh-Hant-TW", ""), audit.values_locale("values-b+zh+Hant+TW"))


if __name__ == "__main__":
    unittest.main()
