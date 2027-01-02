class_name Course
extends Node3D
## Everything one mission puts on the road, and the rules that judge the drive.

signal ended(passed: bool, stars: int, reason: String)

const MAX_FAULTS := 5
const LIGHT_CYCLE := 14.0  # red for the first half

var road: Road
var car: Car
var mission: Dictionary
var faults := 0
var time := 0.0
var message := ""
var progress := 0  # samples driven towards the finish
var goal := 0  # samples to the finish
var over := false

var _last := 0
var _message_left := 0.0
var _stops: Array = []  # {i, done, passed}
var _lights: Array = []  # {i, red, lamps, passed, offset}
var _traffic: Array = []  # {node, at, speed}
var _cooldown := {}  # rule -> seconds until it can count again
var _bay := Transform3D()
var _steps: Array = []  # {kind, i, marker}
var _step := 0
var _dwell := 0.0
var _people: Array = []  # {node, i, across, walking, done}
var _slow: Array = []  # {node, at, passed}
var _speed_was := 0.0
var _sample_left := 0.25

func setup(p_road: Road, p_car: Car, p_mission: Dictionary) -> void:
	road = p_road
	car = p_car
	mission = p_mission
	var n := road.samples.size()
	_last = road.nearest(car.position)
	goal = wrapi(_index(mission.to) - _index(mission.from), 0, n)
	for s: Array in mission.get("steps", []):
		_add_step(s[0], _index(s[1]))
	for f: float in mission.get("crossings", []):
		_add_crossing(_index(f))
	for f: float in mission.get("slow", []):
		_add_slow(_index(f))
	for f: float in mission.get("stops", []):
		_add_stop(_index(f))
	for f: float in mission.get("lights", []):
		_add_light(_index(f), _lights.size() * 5.0)
	for k in mission.get("cones", []).size():
		_add_cone(_index(mission.cones[k]), -3.9 if k % 2 == 0 else -1.0)
	for k in int(mission.get("traffic", 0)):
		_add_traffic(wrapi(_index(mission.from) + 30 + k * n / int(mission.traffic), 0, n), 7.0 + k % 3)
	if mission.has("park"):
		_build_bay(_index(mission.park))
		goal = 0
	else:
		_build_gate(_index(mission.to))
	car.body_entered.connect(_hit)

func _index(metres: float) -> int:
	return road.index_at(metres)

func _forward(i: int) -> Vector3:
	return (road.samples[(i + 1) % road.samples.size()] - road.samples[i]).normalized()

## A point on the road. Negative "across" is the driver's own (right-hand) lane.
func _point(i: int, across: float, up := 0.0) -> Vector3:
	return road.samples[i] + road.side(i) * across + Vector3.UP * up

func _box(size: Vector3, at: Vector3, color: Color, yaw := 0.0, glow := false) -> MeshInstance3D:
	var mesh := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = size
	mesh.mesh = box
	var m := Road.material(color)
	if glow:
		m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mesh.material_override = m
	mesh.position = at
	mesh.rotation.y = yaw
	add_child(mesh)
	return mesh

func _yaw(i: int) -> float:
	var f := _forward(i)
	return atan2(f.x, f.z)

func _sign(i: int, text: String, color: Color) -> void:
	var at := _point(i, -Road.HALF_WIDTH - 0.6)
	_box(Vector3(0.12, 2.4, 0.12), at + Vector3.UP * 1.2, Color("9aa0a8"))
	_box(Vector3(1.3, 1.0, 0.1), at + Vector3.UP * 2.8, color, _yaw(i))
	var label := Label3D.new()
	label.text = text
	label.font = preload("res://font.ttf")
	label.font_size = 96
	label.pixel_size = 0.004
	label.position = at + Vector3.UP * 2.8 - _forward(i) * 0.07
	label.rotation.y = _yaw(i) + PI
	add_child(label)

func _add_stop(i: int) -> void:
	_sign(i, "STOP", Color("c8102e"))
	_box(Vector3(Road.HALF_WIDTH - 0.3, 0.03, 0.5), _point(i, -2.45, 0.06), Color.WHITE, _yaw(i), true)
	_stops.append({"i": i, "done": false, "passed": false})

func _add_light(i: int, offset: float) -> void:
	var at := _point(i, -Road.HALF_WIDTH - 0.5)
	_box(Vector3(0.18, 4.0, 0.18), at + Vector3.UP * 2.0, Color("333840"))
	_box(Vector3(0.6, 1.3, 0.4), at + Vector3.UP * 4.4, Color("17181a"), _yaw(i))
	var lamps := []
	for k in 2:
		lamps.append(_box(Vector3(0.36, 0.36, 0.08), at + Vector3.UP * (4.7 - k * 0.6) - _forward(i) * 0.22,
			Color.BLACK, _yaw(i), true))
	_box(Vector3(Road.HALF_WIDTH - 0.3, 0.03, 0.5), _point(i, -2.45, 0.06), Color.WHITE, _yaw(i), true)
	_lights.append({"i": i, "red": true, "lamps": lamps, "passed": false, "offset": offset})

func _add_cone(i: int, across: float) -> void:
	var cone := RigidBody3D.new()
	cone.mass = 3.0
	cone.add_to_group("cone")
	var shape := CollisionShape3D.new()
	var cylinder := CylinderShape3D.new()
	cylinder.radius = 0.3
	cylinder.height = 0.9
	shape.shape = cylinder
	cone.add_child(shape)
	var mesh := MeshInstance3D.new()
	var tapered := CylinderMesh.new()
	tapered.top_radius = 0.07
	tapered.bottom_radius = 0.33
	tapered.height = 0.9
	mesh.mesh = tapered
	mesh.material_override = Road.material(Color("ff6a1f"))
	cone.add_child(mesh)
	cone.position = _point(i, across, 0.5)
	add_child(cone)

func _vehicle_box(model: String) -> AnimatableBody3D:
	var body := AnimatableBody3D.new()
	body.add_to_group("traffic")
	body.sync_to_physics = false
	var shape := CollisionShape3D.new()
	var box := BoxShape3D.new()
	box.size = Vector3(2.0, 1.3, 3.7)
	shape.shape = box
	shape.position.y = 0.95
	body.add_child(shape)
	var mine := "res://models/custom/vehicles/traffic%d.glb" % (1 + ["red", "green", "yellow", "purple"].find(model))
	if ResourceLoader.exists(mine):
		var own: Node3D = load(mine).instantiate()
		Models.fit(own, 4.0)
		body.add_child(own)
	else:
		var look: Node3D = load("res://models/vehicles/vehicle-truck-%s.glb" % model).instantiate()
		look.scale = Vector3.ONE * Car.MODEL_SCALE
		body.add_child(look)
	add_child(body)
	return body

## Oncoming vehicles in the other lane.
func _add_traffic(i: int, speed: float) -> void:
	var colors := ["red", "green", "yellow", "purple"]
	_traffic.append({"node": _vehicle_box(colors[_traffic.size() % 4]), "at": float(i), "speed": speed})
	_move_traffic(_traffic.back(), 0.0)

func _move_traffic(t: Dictionary, delta: float) -> void:
	var n := road.samples.size()
	t.at = fposmod(t.at - t.speed * delta / Road.STEP, n)
	var i := int(t.at)
	var j := (i + 1) % n
	var k: float = t.at - i
	var p: Vector3 = _point(i, 2.45).lerp(_point(j, 2.45), k)
	t.node.transform = Transform3D(Basis.looking_at(-_forward(i), Vector3.UP, true), p)

func _build_gate(i: int) -> void:
	var green := Color("22c55e")
	for s: float in [-1.0, 1.0]:
		_box(Vector3(0.3, 4.6, 0.3), _point(i, s * (Road.HALF_WIDTH + 0.3), 2.3), green, _yaw(i), true)
	_box(Vector3(Road.HALF_WIDTH * 2 + 0.9, 0.5, 0.2), _point(i, 0, 4.7), green, _yaw(i), true)

func _build_bay(i: int) -> void:
	var across := -3.6
	var centre := _point(i, across)
	_bay = Transform3D(Basis.looking_at(_forward(i), Vector3.UP, true), centre)
	var yellow := Color("facc15")
	for s: float in [-1.0, 1.0]:
		_box(Vector3(0.14, 0.03, 6.4), centre + road.side(i) * 1.35 * s + Vector3.UP * 0.07, yellow, _yaw(i), true)
		_box(Vector3(2.7, 0.03, 0.14), centre + _forward(i) * 3.2 * s + Vector3.UP * 0.07, yellow, _yaw(i), true)
		# A parked vehicle in front and behind.
		var other := _vehicle_box("red" if s > 0 else "green")
		other.transform = Transform3D(_bay.basis, centre + _forward(i) * 5.8 * s)

func _person(shirt: Color, move := "idle") -> Node3D:
	var node := Node3D.new()
	# Your own people (models/custom/people/person1.glb ...) are used when present.
	var mine := []
	for k in range(1, 13):
		var path := "res://models/custom/people/person%d.glb" % k
		if ResourceLoader.exists(path):
			mine.append(path)
	if not mine.is_empty():
		var body: Node3D = load(mine[(_people.size() + _steps.size()) % mine.size()]).instantiate()
		Models.stand(body, 1.75)
		node.add_child(body)
		_animate(body, move)
		add_child(node)
		return node
	for part in [[Vector3(0.18, 0.8, 0.18), Vector3(-0.13, 0.4, 0), Color("22304d")],
			[Vector3(0.18, 0.8, 0.18), Vector3(0.13, 0.4, 0), Color("22304d")],
			[Vector3(0.52, 0.65, 0.3), Vector3(0, 1.12, 0), shirt]]:
		var mesh := MeshInstance3D.new()
		var box := BoxMesh.new()
		box.size = part[0]
		mesh.mesh = box
		mesh.material_override = Road.material(part[2])
		mesh.position = part[1]
		node.add_child(mesh)
	var head := MeshInstance3D.new()
	var ball := SphereMesh.new()
	ball.radius = 0.17
	ball.height = 0.34
	head.mesh = ball
	head.material_override = Road.material(Color("6b4430"))
	head.position = Vector3(0, 1.64, 0)
	node.add_child(head)
	add_child(node)
	return node

## Plays the model's walking or standing animation, if it has one.
func _animate(body: Node, move: String) -> void:
	for player: AnimationPlayer in body.find_children("*", "AnimationPlayer", true, false):
		for clip in player.get_animation_list():
			if move in String(clip).to_lower():
				player.get_animation(clip).loop_mode = Animation.LOOP_LINEAR
				player.play(clip)
				return

## A passenger or drop point beside the driver's lane, with a marked place to stop.
func _add_step(kind: String, i: int) -> void:
	var marker := Node3D.new()
	add_child(marker)
	var color := Color("22c55e") if kind == "pick" else Color("38bdf8")
	var pad := _box(Vector3(3.6, 0.03, 7.0), _point(i, -2.45, 0.05), Color(color, 1.0).darkened(0.25), _yaw(i), true)
	pad.reparent(marker)
	var sign_at := _point(i, -Road.HALF_WIDTH - 1.2)
	_box(Vector3(0.14, 3.2, 0.14), sign_at + Vector3.UP * 1.6, Color("9aa0a8")).reparent(marker)
	_box(Vector3(1.1, 0.6, 0.1), sign_at + Vector3.UP * 3.3, color, _yaw(i), true).reparent(marker)
	var person: Node3D = null
	if kind == "pick":
		person = _person(Color("f59e0b"))
		person.position = _point(i, -Road.HALF_WIDTH - 0.5)
		person.rotation.y = atan2(road.side(i).x, road.side(i).z)  # facing the road
		person.reparent(marker)
	marker.visible = _steps.is_empty()
	_steps.append({"kind": kind, "i": i, "marker": marker})

func _add_crossing(i: int) -> void:
	for k in 7:
		_box(Vector3(0.7, 0.03, 2.6), _point(i, -4.2 + k * 1.4, 0.06), Color("f4f4ee"), _yaw(i), true)
	_sign(wrapi(i - 10, 0, road.samples.size()), "SLOW", Color("b45309"))
	var person := _person(Color("c026d3") if _people.size() % 2 == 0 else Color("0d9488"), "walk")
	person.position = _point(i, -6.4)
	person.rotation.y = atan2(road.side(i).x, road.side(i).z)  # facing the way they cross
	_people.append({"node": person, "i": i, "across": -6.4, "walking": false, "done": false})

func _add_slow(i: int) -> void:
	var body := _vehicle_box("yellow")
	var load_box := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = Vector3(2.1, 1.5, 2.4)
	load_box.mesh = box
	load_box.material_override = Road.material(Color("b08457"))
	load_box.position = Vector3(0, 2.1, -0.7)
	body.add_child(load_box)
	var t := {"node": body, "at": float(i), "passed": false}
	_slow.append(t)
	_move_slow(t, 0.0)

func _move_slow(t: Dictionary, delta: float) -> void:
	var n := road.samples.size()
	var behind := wrapi(int(t.at) - road.nearest(car.global_position), -n / 2, n / 2)
	var off := Vector2(car.global_position.x, car.global_position.z)
	var lane := _point(wrapi(int(t.at) - behind, 0, n), -2.45)
	# It waits rather than drive into the back of the learner.
	var blocked := behind < 0 and behind > -9 and off.distance_to(Vector2(lane.x, lane.z)) < 2.4
	if not blocked:
		t.at = fposmod(t.at + 4.0 * delta / Road.STEP, n)
	var i := int(t.at)
	var p: Vector3 = _point(i, -2.45).lerp(_point((i + 1) % n, -2.45), t.at - i)
	t.node.transform = Transform3D(Basis.looking_at(_forward(i), Vector3.UP, true), p)

## What to do next and how far it is, for the screen.
func objective() -> String:
	var here := road.nearest(car.global_position)
	var n := road.samples.size()
	if _step < _steps.size():
		var s: Dictionary = _steps[_step]
		var gap := maxi(0, wrapi(s.i - here, -20, n - 20))
		return "%s %d m" % ["Pick up" if s.kind == "pick" else "Drop off", int(gap * Road.STEP)]
	for t in _slow:
		if not t.passed:
			return "Overtake the lorry"
	return "Gate %d m" % int(metres_left())

func seconds_left() -> int:
	return int(maxf(0.0, mission.get("time_limit", 0) - time))

func say(text: String) -> void:
	message = text
	_message_left = 2.5

func fault(rule: String, text: String, rest := 4.0) -> void:
	if over or _cooldown.get(rule, 0.0) > 0.0:
		return
	_cooldown[rule] = rest
	faults += 1
	if OS.is_debug_build() and OS.has_environment("FAULTS"):
		print("fault %s at %d m, %.0f km/h" % [text, road.nearest(car.global_position) * Road.STEP, car.forward_speed() * 3.6])
	say("%s  (%d of %d)" % [text, faults, MAX_FAULTS])
	if faults >= MAX_FAULTS:
		_end(false, "Too many mistakes")

func _hit(body: Node) -> void:
	if body.is_in_group("cone"):
		fault("cone%d" % body.get_instance_id(), "You hit a cone", 999.0)
	elif body.is_in_group("traffic"):
		fault("crash", "You hit a vehicle", 5.0)
		faults += 1
		if faults >= MAX_FAULTS:
			_end(false, "Crashed")
	elif body.is_in_group("hazard"):
		fault("wall", "You hit something", 4.0)

func _end(passed: bool, reason: String) -> void:
	if over:
		return
	over = true
	var earned := 0
	if passed:
		earned = 1 + int(faults == 0) + int(time <= Missions.par(mission))
	ended.emit(passed, earned, reason)

func _physics_process(delta: float) -> void:
	if over:
		return
	time += delta
	for rule in _cooldown:
		_cooldown[rule] -= delta
	_message_left -= delta
	if _message_left <= 0:
		message = ""
	var waiting := _people.filter(func(w): return w.walking and absf(w.across) < 5.0)
	for t in _traffic:
		var held := false
		for w in waiting:
			var ahead := wrapi(int(t.at) - w.i, -road.samples.size() / 2, road.samples.size() / 2)
			held = held or (ahead > 1 and ahead < 7)
		if not held:
			_move_traffic(t, delta)
	for t in _slow:
		_move_slow(t, delta)

	var n := road.samples.size()
	var i := road.nearest(car.global_position)
	progress += wrapi(i - _last, -n / 2, n / 2)
	_last = i
	var speed := absf(car.forward_speed())
	var kmh := speed * 3.6
	var off := Vector2(road.samples[i].x - car.global_position.x, road.samples[i].z - car.global_position.z).length()

	if mission.has("time_limit") and time > mission.time_limit:
		_end(false, "Out of time")
		return
	for w in _people:
		if w.done:
			continue
		var gap := wrapi(w.i - i, -n / 2, n / 2)
		if not w.walking and gap >= 0 and gap <= 24:
			w.walking = true
		if w.walking:
			w.across += 1.8 * delta
			w.node.position = _point(w.i, w.across)
			w.done = w.across >= 6.4
		var local: Vector3 = car.global_transform.affine_inverse() * w.node.global_position
		if absf(local.x) < car.spec.body.x / 2 + 0.25 and absf(local.z) < car.spec.body.z / 2 + 0.25:
			_end(false, "You hit a person")
			return
	for t in _slow:
		if not t.passed and wrapi(i - int(t.at), -n / 2, n / 2) >= 6:
			t.passed = true
			say("Clean overtake" if faults == 0 else "Overtaken")
	if mission.get("smooth", false):
		_sample_left -= delta
		if _sample_left <= 0.0:
			_sample_left = 0.25
			if _speed_was > 4.0 and (_speed_was - speed) / 0.25 > 7.0:
				fault("harsh", "Too harsh: brake gently with a passenger")
			_speed_was = speed
	if _step < _steps.size():
		var step: Dictionary = _steps[_step]
		var gap := wrapi(step.i - i, -n / 2, n / 2)
		if gap >= -4 and gap <= 4 and speed < 0.4:
			_dwell += delta
			say("Passenger getting in..." if step.kind == "pick" else "Dropping off...")
			if _dwell >= 1.5:
				_dwell = 0.0
				step.marker.visible = false
				_step += 1
				say("Well done. Carry on")
				if _step < _steps.size():
					_steps[_step].marker.visible = true
		else:
			_dwell = 0.0
			if gap < -8 and gap > -40:
				_end(false, "You drove past the stop")
				return

	if off > Road.HALF_WIDTH + 0.6:
		fault("offroad", "Stay on the road")
	if mission.has("limit") and kmh > mission.limit + 2.0:
		fault("speed", "Too fast: the limit is %d" % mission.limit)
	if mission.has("rough_limit") and road.surface(i) == "rough" and kmh > mission.rough_limit + 2.0:
		fault("rough", "Slow down on the bad road")

	for s in _stops:
		var gap := wrapi(s.i - i, -n / 2, n / 2)  # samples still to go
		if gap >= 0 and gap <= 5 and speed < 0.4 and not s.done:
			s.done = true
			say("Good stop. Carry on")
		if gap < -1 and gap > -20 and not s.passed:
			s.passed = true
			if not s.done:
				fault("stop%d" % s.i, "You did not stop", 999.0)
	for l in _lights:
		var red := fmod(time + l.offset, LIGHT_CYCLE) < LIGHT_CYCLE / 2
		l.red = red
		for k in 2:
			var lit: bool = (k == 0) == red
			var color := Color("ef4444") if k == 0 else Color("22c55e")
			l.lamps[k].material_override.albedo_color = color if lit else color.darkened(0.85)
		var gap := wrapi(l.i - i, -n / 2, n / 2)
		if gap < -1 and gap > -20 and not l.passed:
			l.passed = true
			if red:
				fault("light%d" % l.i, "You ran a red light", 999.0)

	if mission.has("park"):
		var local := _bay.affine_inverse() * car.global_position
		var straight := car.global_transform.basis.z.dot(_bay.basis.z)
		var inside := absf(local.x) < 0.7 and absf(local.z) < 1.2 and straight > 0.95
		if inside and speed < 0.3:
			if car.gear == "P":
				_end(true, "Parked")
			else:
				say("Good. Now select P")
	elif progress >= goal:
		if _step < _steps.size():
			_end(false, "You still had a stop to make")
		elif _slow.any(func(t): return not t.passed):
			_end(false, "You did not overtake")
		else:
			_end(true, "You reached the gate")

## Sample to aim the gold marker at, or -1 for none. Used by the screen too.
func metres_left() -> float:
	if mission.has("park"):
		return car.global_position.distance_to(_bay.origin)
	return maxf(0.0, (goal - progress) * Road.STEP)
