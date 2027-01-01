class_name Controls
extends Control
## Steering wheel, pedals, gear lever and buttons, drawn and multi-touch.

signal camera_pressed
signal reset_pressed
signal menu_pressed

var throttle := 0.0
var brake := 0.0
var steer := 0.0
var gear := "P"
var speed_kmh := 0.0
var note := ""
var info := ""  # mission, distance, time, mistakes

var _fingers := {}  # touch index -> what it is holding
var _turn := 0.0  # wheel angle in radians
var _last_angle := 0.0
var _font: Font = preload("res://font.ttf")
const LOCK := 2.4

func _ready() -> void:
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	mouse_filter = Control.MOUSE_FILTER_IGNORE

func wheel_centre() -> Vector2:
	return Vector2(190, size.y - 185)

func rects() -> Dictionary:
	var s := size
	var out := {
		"gas": Rect2(s.x - 150, s.y - 290, 115, 260),
		"brake": Rect2(s.x - 320, s.y - 205, 140, 175),
		"camera": Rect2(s.x - 190, 24, 160, 66),
		"reset": Rect2(s.x - 370, 24, 160, 66),
		"menu": Rect2(30, 24, 130, 66),
	}
	var names := ["P", "R", "N", "D"]
	for i in 4:
		out["gear_" + names[i]] = Rect2(s.x - 425, s.y - 500 + i * 70, 76, 62)
		out["gear_" + names[i]].position.x = s.x - 420
	return out

func _input(event: InputEvent) -> void:
	if not is_visible_in_tree():
		return
	if event is InputEventScreenTouch:
		if event.pressed:
			_press(event.index, make_input_local(event).position)
		else:
			_fingers.erase(event.index)
	elif event is InputEventScreenDrag and _fingers.get(event.index) == "wheel":
		var angle: float = (make_input_local(event).position - wheel_centre()).angle()
		_turn = clampf(_turn + wrapf(angle - _last_angle, -PI, PI), -LOCK, LOCK)
		_last_angle = angle

func _press(index: int, at: Vector2) -> void:
	if at.distance_to(wheel_centre()) < 200:
		_fingers[index] = "wheel"
		_last_angle = (at - wheel_centre()).angle()
		return
	for key in rects():
		if not rects()[key].grow(8).has_point(at):
			continue
		if key.begins_with("gear_"):
			shift(key.substr(5))
		elif key == "camera":
			camera_pressed.emit()
		elif key == "reset":
			reset_pressed.emit()
		elif key == "menu":
			menu_pressed.emit()
		else:
			_fingers[index] = key
		return

## Like a real automatic: brake and be stopped to leave P or change direction.
func shift(to: String) -> void:
	if to == gear:
		return
	if (to == "P" or to == "R" or (to == "D" and gear == "R")) and absf(speed_kmh) > 4.0:
		note = "Stop before changing to " + to
		return
	if gear == "P" and brake < 0.5:
		note = "Hold the brake to leave Park"
		return
	gear = to
	note = ""

func release_all() -> void:
	_fingers.clear()
	_turn = 0.0

func _process(delta: float) -> void:
	var held := _fingers.values()
	var gas := "gas" in held or Input.is_physical_key_pressed(KEY_UP)
	var stop := "brake" in held or Input.is_physical_key_pressed(KEY_DOWN)
	throttle = move_toward(throttle, 1.0 if gas else 0.0, delta * 3.0)
	brake = move_toward(brake, 1.0 if stop else 0.0, delta * 4.0)
	var keys := float(Input.is_physical_key_pressed(KEY_LEFT)) - float(Input.is_physical_key_pressed(KEY_RIGHT))
	if keys != 0:
		_turn = clampf(_turn - keys * delta * 4.0, -LOCK, LOCK)
	elif not "wheel" in held:
		_turn = move_toward(_turn, 0.0, delta * 5.0)
	steer = -_turn / LOCK
	queue_redraw()

func _text(at: Vector2, text: String, px: int, color := Color.WHITE) -> void:
	var w := _font.get_string_size(text, HORIZONTAL_ALIGNMENT_LEFT, -1, px).x
	draw_string(_font, at + Vector2(-w / 2, px * 0.36), text, HORIZONTAL_ALIGNMENT_LEFT, -1, px, color)

func _panel(rect: Rect2, color: Color) -> void:
	var box := StyleBoxFlat.new()
	box.bg_color = color
	box.set_corner_radius_all(16)
	draw_style_box(box, rect)

func _draw() -> void:
	var dim := Color(0.03, 0.06, 0.12, 0.55)
	var lit := Color("ff552e")
	var r := rects()
	var c := wheel_centre()
	draw_circle(c, 150, Color(0.02, 0.02, 0.03, 0.30))
	draw_arc(c, 138, 0, TAU, 64, Color(0.07, 0.07, 0.09, 0.95), 30, true)
	for a in [0.0, PI / 2, PI]:
		draw_line(c, c + Vector2.from_angle(a + _turn) * 128, Color(0.1, 0.1, 0.12, 0.95), 22, true)
	draw_circle(c, 40, Color("1a1c20"))
	draw_circle(c + Vector2.from_angle(-PI / 2 + _turn) * 138, 9, lit)
	for key in ["gas", "brake"]:
		var on: bool = key in _fingers.values()
		_panel(r[key], lit if on else dim)
		for i in 4:
			var y: float = r[key].position.y + 28 + i * 24
			draw_line(Vector2(r[key].position.x + 20, y), Vector2(r[key].end.x - 20, y), Color(1, 1, 1, 0.35), 6)
		_text(Vector2(r[key].get_center().x, r[key].end.y - 30), key.to_upper(), 26)
	for g in ["P", "R", "N", "D"]:
		_panel(r["gear_" + g], lit if g == gear else dim)
		_text(r["gear_" + g].get_center(), g, 32)
	for key in ["camera", "reset", "menu"]:
		_panel(r[key], dim)
		_text(r[key].get_center(), {"camera": "Camera", "reset": "Reset", "menu": "Pause"}[key], 26)
	var mid := Vector2(size.x / 2, 66)
	_panel(Rect2(mid.x - 110, mid.y - 45, 220, 80), dim)
	_text(mid + Vector2(0, -5), "%d km/h" % int(absf(speed_kmh)), 44)
	if info != "":
		var iw := _font.get_string_size(info, HORIZONTAL_ALIGNMENT_LEFT, -1, 24).x
		_panel(Rect2(size.x / 2 - iw / 2 - 18, 114, iw + 36, 44), dim)
		_text(Vector2(size.x / 2, 136), info, 24)
	if note != "":
		var w := _font.get_string_size(note, HORIZONTAL_ALIGNMENT_LEFT, -1, 28).x
		_panel(Rect2(size.x / 2 - w / 2 - 20, 168, w + 40, 54), dim)
		_text(Vector2(size.x / 2, 195), note, 28)
