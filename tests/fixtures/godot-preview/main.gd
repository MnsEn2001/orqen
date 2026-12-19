extends Node2D

const REVISION := "one"
var taps := 0
var read_ok := false

func _ready() -> void:
	var data := FileAccess.get_file_as_string("res://fixture.json")
	var parsed: Variant = JSON.parse_string(data)
	read_ok = parsed is Dictionary and parsed.get("probe") == "included"
	if not read_ok:
		push_error("Preview fixture data is missing")
		get_tree().quit(1)
		return
	var button := Button.new()
	button.text = "Tap me (" + REVISION + ")"
	button.position = Vector2(80, 80)
	button.custom_minimum_size = Vector2(240, 80)
	button.pressed.connect(func():
		taps += 1
		button.text = "Taps: " + str(taps))
	add_child(button)
	print("PREVIEW_FIXTURE_READY ", REVISION)
	if "--orqen-smoke" in OS.get_cmdline_user_args():
		_smoke.call_deferred(button)

func _smoke(button: Button) -> void:
	await get_tree().process_frame
	button.pressed.emit()
	if taps != 1 or button.text != "Taps: 1":
		push_error("Preview fixture did not process button signal")
		get_tree().quit(1)
		return
	print("PREVIEW_FIXTURE_SIGNAL_OK")
	get_tree().quit(0)
