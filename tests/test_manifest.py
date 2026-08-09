from pathlib import Path
import xml.etree.ElementTree as ET

root_dir = Path(__file__).resolve().parents[1]
manifest_path = root_dir / "app" / "src" / "main" / "AndroidManifest.xml"
assert manifest_path.exists(), f"missing manifest: {manifest_path}"

android = "{http://schemas.android.com/apk/res/android}"
manifest = ET.parse(manifest_path).getroot()
assert manifest.attrib.get("package") == "com.steamedhams.pastey"
assert manifest.attrib.get(android + "versionCode") == "1"
assert manifest.attrib.get(android + "versionName") == "1.0"

permissions = [
    node.attrib.get(android + "name")
    for node in manifest.findall("uses-permission")
]
assert permissions == ["android.permission.INTERNET"], permissions

sdk = manifest.find("uses-sdk")
assert sdk is not None
assert sdk.attrib.get(android + "minSdkVersion") == "23"
assert sdk.attrib.get(android + "targetSdkVersion") == "36"

activities = manifest.findall("./application/activity")
application = manifest.find("application")
assert application is not None
assert application.attrib.get(android + "icon") == "@drawable/ic_pastey"
assert application.attrib.get(android + "allowBackup") == "false"
assert application.attrib.get(android + "usesCleartextTraffic") == "false"
assert not manifest.findall("./application/service")
assert not manifest.findall("./application/receiver")
assert not manifest.findall("./application/provider")
assert activities, "no activity declared"

assert len(activities) == 1, "expected exactly one activity"
activity = activities[0]
assert activity.attrib.get(android + "exported") == "true"
assert activity.attrib.get(android + "label") == "Create Pastey URL"

filters = activity.findall("intent-filter")
for expected_action in ["android.intent.action.PROCESS_TEXT", "android.intent.action.SEND"]:
    matching_filters = []
    for intent_filter in filters:
        actions = {
            action.attrib.get(android + "name")
            for action in intent_filter.findall("action")
        }
        if expected_action in actions:
            matching_filters.append(intent_filter)
    assert len(matching_filters) == 1, f"expected one filter for {expected_action}"
    intent_filter = matching_filters[0]
    assert {
        action.attrib.get(android + "name")
        for action in intent_filter.findall("action")
    } == {expected_action}
    assert {
        category.attrib.get(android + "name")
        for category in intent_filter.findall("category")
    } == {"android.intent.category.DEFAULT"}
    assert {
        data.attrib.get(android + "mimeType")
        for data in intent_filter.findall("data")
    } == {"text/plain"}

all_actions = {
    action.attrib.get(android + "name")
    for action in manifest.findall("./application/activity/intent-filter/action")
}
assert "android.intent.action.MAIN" not in all_actions
assert "android.intent.category.LAUNCHER" not in {
    category.attrib.get(android + "name")
    for category in manifest.findall("./application/activity/intent-filter/category")
}
print("test_manifest: passed")
