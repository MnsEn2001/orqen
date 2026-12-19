extends Node

# Injected only into the disposable visual-test pack. No device-wide input.
const OUTPUT := @ORQEN_OUTPUT@
const NONCE := @ORQEN_NONCE@
const TARGETS := ["start", "start game", "play", "play game", "new game", "เริ่ม", "เริ่มเกม", "เริ่มเล่น", "เล่น", "เล่นเกม", "เกมใหม่"]
var pressed := false

func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	call_deferred("_probe")

func _delay(seconds: float) -> void:
	await get_tree().create_timer(seconds, true, false, true).timeout

func _probe() -> void:
	await _delay(1.35)
	var viewport := get_viewport()
	var initial := get_tree().current_scene
	var initial_id: int = initial.get_instance_id() if is_instance_valid(initial) else 0
	var report := {"nonce": NONCE, "before": await _capture(viewport, "visual-before.png"), "after": {},
		"button": "not_found", "scene_changed": false}
	var candidates: Array = _start_buttons(initial, viewport) if is_instance_valid(initial) else []
	if candidates.size() == 1:
		var button := candidates[0] as Button
		button.pressed.connect(func(): pressed = true, CONNECT_ONE_SHOT)
		var position := button.get_global_transform_with_canvas() * (button.size * 0.5)
		var click := InputEventMouseButton.new()
		click.position = position
		click.global_position = position
		click.button_index = MOUSE_BUTTON_LEFT
		click.button_mask = MOUSE_BUTTON_MASK_LEFT
		click.pressed = true
		viewport.push_input(click, true)
		await _delay(0.12)
		var release := click.duplicate() as InputEventMouseButton
		release.pressed = false
		release.button_mask = 0
		viewport.push_input(release, true)
		await _delay(1.1)
		var scene := get_tree().current_scene
		report["button"] = "responded" if pressed else "no_response"
		report["scene_changed"] = is_instance_valid(scene) and initial_id != 0 and scene.get_instance_id() != initial_id
		report["after"] = await _capture(viewport, "visual-after.png")
	elif candidates.size() > 1:
		report["button"] = "ambiguous"
	var result := FileAccess.open(OUTPUT.path_join("visual-report.json"), FileAccess.WRITE)
	if result != null:
		result.store_string(JSON.stringify(report))
		result.flush()
		result.close()
		var done := FileAccess.open(OUTPUT.path_join("visual.done"), FileAccess.WRITE)
		if done != null:
			done.store_string(NONCE)
			done.close()
	get_tree().quit()

func _start_buttons(scene: Node, viewport: Viewport) -> Array:
	var found: Array = []
	var pending: Array[Node] = [scene]
	var examined := 0
	while not pending.is_empty() and examined < 4096:
		var node := pending.pop_back() as Node
		examined += 1
		if node is Button:
			var button := node as Button
			var label := button.text.strip_edges().to_lower()
			var center := button.get_global_transform_with_canvas() * (button.size * 0.5)
			if label in TARGETS and not button.disabled and button.is_visible_in_tree() \
					and button.get_viewport() == viewport and viewport.get_visible_rect().has_point(center):
				found.append(button)
				if found.size() > 1:
					break
		for child in node.get_children():
			pending.append(child)
	# Never guess if the scan is truncated: a second candidate may be hidden later in the tree.
	if not pending.is_empty() and found.size() < 2:
		return []
	return found

func _capture(viewport: Viewport, filename: String) -> Dictionary:
	await RenderingServer.frame_post_draw
	var texture := viewport.get_texture()
	if texture == null:
		return {}
	var image := texture.get_image()
	if image == null or image.is_empty():
		return {}
	var width := image.get_width()
	var height := image.get_height()
	var dark := 0
	for y in range(12):
		for x in range(12):
			var pixel := image.get_pixel(int((x + 0.5) * width / 12.0), int((y + 0.5) * height / 12.0))
			if maxf(pixel.r, maxf(pixel.g, pixel.b)) < 0.035:
				dark += 1
	var largest := maxi(width, height)
	if largest > 960:
		image.resize(maxi(1, int(float(width) * 960.0 / largest)), maxi(1, int(float(height) * 960.0 / largest)), Image.INTERPOLATE_BILINEAR)
	if image.save_png(OUTPUT.path_join(filename)) != OK:
		return {}
	return {"width": width, "height": height, "dark": dark >= 142}
