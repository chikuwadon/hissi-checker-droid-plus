"""Conservative comparison of app Gradle version-only changes."""
import re

_VERSION = re.compile(r"(?m)^([ \t]*)(versionCode|versionName)[ \t]*=[ \t]*(?:[0-9]+|'[0-9A-Za-z.+-]+')[ \t]*$")

def version_only(before: str, after: str) -> bool:
    """True only when both files differ exclusively in two literal version fields."""
    def normalize(source):
        matches = list(_VERSION.finditer(source))
        if sorted(m.group(2) for m in matches) != ["versionCode", "versionName"]:
            return None
        return _VERSION.sub(lambda m: m.group(1) + m.group(2), source)
    a, b = normalize(before), normalize(after)
    return before != after and a is not None and a == b
