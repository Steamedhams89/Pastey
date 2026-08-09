from pathlib import Path

root = Path(__file__).resolve().parents[1]
activity = root / "app" / "src" / "main" / "java" / "com" / "steamedhams" / "pastey" / "PasteActivity.java"
assert activity.exists(), f"missing activity: {activity}"
source = activity.read_text(encoding="utf-8")

required_wiring = [
    "Intent.ACTION_PROCESS_TEXT",
    "Intent.ACTION_SEND",
    "Intent.EXTRA_PROCESS_TEXT",
    "Intent.EXTRA_TEXT",
    "intent.getAction()",
    "intent.getType()",
    "TextResolver.resolve",
    "https://paste.rs/",
    "UploadTask",
    "getLastNonConfigurationInstance()",
    "onRetainNonConfigurationInstance()",
    "isChangingConfigurations()",
    "task.attach(this)",
    "task.detach(this)",
    "task.cancel()",
    "runOnUiThread",
    "ClipboardManager",
    "setPrimaryClip",
    "Pastey URL copied",
    "finish()",
]
for token in required_wiring:
    assert token in source, f"PasteActivity missing required wiring: {token}"

print("test_activity_contract: passed")
