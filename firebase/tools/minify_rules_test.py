"""Checks of minify_rules.py that the rules tests alone would not point to directly. Run in the rules workflow."""
import minify_rules as m

SAMPLE = """rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    // A comment saying request.resource.data must disappear without being changed into code.
    function isNumberOk(number) {
      let path = /databases/$(database)/documents/settings/$(number);
      return number is number && exists(path) && resource.data.owner == 'number';
    }
    match /settings/{setting} {
      allow update: if isNumberOk(setting) && request.resource.data.diff(resource.data).affectedKeys().hasOnly(['a']);
    }
  }
}
"""

out = m.minify(SAMPLE)
assert "//" not in out, "comments are removed"
assert "is number" in out, "Google's types keep their names"
assert "let path =" in out and "exists(path)" in out, "Google's functions keep their names"
assert "'number'" in out, "text in quotes is never changed"
assert "/settings/" in out and "/documents/" in out, "fixed parts of paths are never changed"
assert ".owner" in out and ".hasOnly(" in out, "fields and Google's methods are never changed"
assert "isNumberOk" not in out and "{setting}" not in out, "names the rules choose are shortened"
# Only the three shared functions still spell the phrases out (resource.data is also inside request.resource.data).
assert out.count("request.resource.data") == 2 and out.count("resource.data") == 4, "each phrase is defined once"
words = {"do", "if", "in", "is", "or", "as", "for", "let"}
fresh = m.short_names(set())
assert not any(next(fresh) in words for _ in range(3000)), "short names are never words of the rules language"
print("minify_rules: all checks passed")
