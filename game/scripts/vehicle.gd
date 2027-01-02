class_name Car
extends VehicleBody3D
## A car or truck with automatic gearbox. Box shapes stand in until the GLB models arrive.

const MODEL_SCALE := 1.35
const MODEL_DROP := -0.50

var spec: Dictionary
var throttle := 0.0
var brake_pedal := 0.0
var steer_input := 0.0  # +1 is full left
var gear := "P"  # P, R, N, D
var surface_grip := 1.0
var drag := 0.0
var box_gear := 1
var rpm := 800.0
var wheels: Array[VehicleWheel3D] = []
var steering_wheel: Node3D
var exterior: Node3D  # hidden in driver view for model vehicles
var interior: Node3D  # shown only in driver view

func setup(id: String) -> void:
	spec = Garage.spec(id)
	var heavy: bool = spec.mass > 3000
	mass = spec.mass
	center_of_mass_mode = RigidBody3D.CENTER_OF_MASS_MODE_CUSTOM
	center_of_mass = Vector3(0, 0.1 if heavy else -0.05, 0)
	can_sleep = false
	contact_monitor = true
	max_contacts_reported = 8
	var size: Vector3 = spec.body
	var shape := CollisionShape3D.new()
	var box := BoxShape3D.new()
	box.size = size
	shape.shape = box
	shape.position.y = 0.6 if heavy else 0.45
	add_child(shape)
	var mine := "res://models/custom/vehicles/%s.glb" % id
	if ResourceLoader.exists(mine):
		_build_own(load(mine).instantiate(), size)
		return
	if spec.model == "":
		_build_wheels(null)
		_build_truck(size)
		return
	var model: Node3D = load("res://models/vehicles/vehicle-truck-%s.glb" % spec.model).instantiate()
	_build_wheels(model)
	exterior = Node3D.new()
	add_child(exterior)
	var body: Node3D = model.find_child("body", true, false)
	body.get_parent().remove_child(body)
	body.owner = null
	body.scale = Vector3.ONE * MODEL_SCALE
	body.position = Vector3(0, 0.4 * MODEL_SCALE + MODEL_DROP, 0)
	exterior.add_child(body)
	model.free()
	_lamps(0.55, 0.45, size.z / 2 + 0.06, -size.z / 2 - 0.06)
	interior = Node3D.new()
	interior.visible = false
	add_child(interior)
	_build_dashboard()

## Your own GLB for this vehicle. The whole model is the body; the physics wheels stay unseen.
func _build_own(model: Node3D, size: Vector3) -> void:
	_build_wheels(null, false)
	exterior = Node3D.new()
	add_child(exterior)
	Models.fit(model, size.z + 0.4)
	var holder := Node3D.new()
	holder.position.y = -0.12
	holder.add_child(model)
	exterior.add_child(holder)
	interior = Node3D.new()
	interior.visible = false
	add_child(interior)
	if spec.mass > 3000:
		_cockpit(spec.eye, 2.25, 3.42, interior)
	else:
		_build_dashboard()

func set_inside(on: bool) -> void:
	if interior:
		interior.visible = on
		exterior.visible = not on

func _build_wheels(model: Node3D, visible_tyres := true) -> void:
	var axles: Array = spec.axles
	for a in axles.size():
		for s: float in [1.0, -1.0]:
			var w := VehicleWheel3D.new()
			w.position = Vector3(spec.track * s, 0.25 if spec.mass > 3000 else 0.15, axles[a])
			w.wheel_radius = spec.radius
			w.wheel_rest_length = 0.16
			w.suspension_travel = 0.22
			w.suspension_stiffness = spec.stiffness
			w.suspension_max_force = spec.mass * 14.0
			w.damping_compression = 0.45
			w.damping_relaxation = 0.6
			w.wheel_roll_influence = 0.25
			w.use_as_steering = a == 0
			w.use_as_traction = a in spec.drive
			if model:
				var part := "wheel-%s-%s" % ["front" if a == 0 else "back", "left" if s > 0 else "right"]
				var mesh: MeshInstance3D = model.find_child(part, true, false).duplicate()
				mesh.position = Vector3.ZERO
				mesh.scale = Vector3.ONE * MODEL_SCALE
				w.add_child(mesh)
			elif visible_tyres:
				var tyre := CylinderMesh.new()
				tyre.top_radius = spec.radius
				tyre.bottom_radius = spec.radius
				tyre.height = 0.28
				var t := _mesh(tyre, Vector3.ZERO, Color("17181a"), w)
				t.rotation.z = PI / 2
				var hub := BoxMesh.new()
				hub.size = Vector3(0.31, spec.radius * 1.2, spec.radius * 0.3)
				_mesh(hub, Vector3.ZERO, Color("b9bec5"), w)
			add_child(w)
			wheels.append(w)

## Driver view for the model vehicles, which have no inside of their own.
func _build_dashboard() -> void:
	var dark := Color("1c1e22")
	var eye: Vector3 = spec.eye
	for s: float in [1.0, -1.0]:
		var pillar := _block(Vector3(0.07, 0.80, 0.07), Vector3(0.82 * s, eye.y - 0.10, 0.62), dark, interior)
		pillar.rotation.x = -0.35
	_block(Vector3(1.75, 0.07, 0.30), Vector3(0, eye.y + 0.32, 0.45), dark, interior)
	_block(Vector3(1.50, 0.06, 1.0), Vector3(0, eye.y - 0.56, 1.35), Color("8d939c"), interior)
	_cockpit(eye, 1.75, 0.55, interior)

func _mesh(mesh: Mesh, at: Vector3, color: Color, parent: Node3D = self) -> MeshInstance3D:
	var node := MeshInstance3D.new()
	node.mesh = mesh
	node.position = at
	var m := Road.material(color, 0.35)
	if color.a < 1.0:
		m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	node.material_override = m
	parent.add_child(node)
	return node

func _block(size: Vector3, at: Vector3, color: Color, parent: Node3D = self) -> MeshInstance3D:
	var box := BoxMesh.new()
	box.size = size
	return _mesh(box, at, color, parent)

func _lamps(half_width: float, y: float, front: float, back: float) -> void:
	for s: float in [1.0, -1.0]:
		_block(Vector3(0.36, 0.14, 0.06), Vector3(half_width * s, y, front), Color("fff6cf"))
		_block(Vector3(0.36, 0.14, 0.06), Vector3(half_width * s, y, back), Color("ff2a1f"))

func _cockpit(seat: Vector3, width: float, dash_z: float, parent: Node3D = self) -> void:
	_block(Vector3(width, 0.20, 0.34), Vector3(0, seat.y - 0.42, dash_z), Color("1c1e22"), parent)
	steering_wheel = Node3D.new()
	steering_wheel.position = Vector3(seat.x, seat.y - 0.36, dash_z - 0.30)
	steering_wheel.rotation.x = -0.42
	parent.add_child(steering_wheel)
	var ring := TorusMesh.new()
	ring.inner_radius = 0.155
	ring.outer_radius = 0.195
	var r := _mesh(ring, Vector3.ZERO, Color("0e0f11"), steering_wheel)
	r.rotation.x = PI / 2
	_block(Vector3(0.34, 0.035, 0.02), Vector3.ZERO, Color("0e0f11"), steering_wheel)
	_block(Vector3(0.035, 0.17, 0.02), Vector3(0, -0.085, 0), Color("0e0f11"), steering_wheel)

func _build_truck(size: Vector3) -> void:
	var paint := Color("1f4e9c")
	var glass := Color(0.55, 0.75, 0.88, 0.16)
	_block(Vector3(1.6, 0.35, size.z), Vector3(0, 0.50, 0), Color("25272b"))
	_block(Vector3(2.45, 0.75, 1.9), Vector3(0, 1.15, 2.65), paint)
	_block(Vector3(2.45, 0.10, 1.9), Vector3(0, 2.75, 2.65), paint)
	for s: float in [1.0, -1.0]:
		for z in [3.55, 1.75]:
			_block(Vector3(0.10, 1.2, 0.10), Vector3(1.17 * s, 2.12, z), paint)
		_block(Vector3(0.03, 1.15, 1.7), Vector3(1.19 * s, 2.12, 2.65), glass)
		_block(Vector3(0.12, 0.34, 0.14), Vector3(1.40 * s, 2.0, 3.45), Color("202227"))
		_block(Vector3(0.22, 0.04, 0.05), Vector3(1.29 * s, 1.85, 3.45), Color("202227"))
	_block(Vector3(2.35, 1.2, 0.08), Vector3(0, 2.1, 1.72), paint)
	_block(Vector3(2.55, 2.2, 4.8), Vector3(0, 2.0, -1.2), Color("e4e1d8"))
	_block(Vector3(2.57, 0.3, 4.82), Vector3(0, 1.6, -1.2), Color("ff552e"))
	_block(Vector3(2.45, 0.3, 0.12), Vector3(0, 0.75, 3.62), Color("202227"))
	_cockpit(spec.eye, 2.25, 3.42)
	_lamps(0.85, 1.0, 3.63, -size.z / 2 - 0.03)

## Speed along the nose in m/s. Negative when reversing.
func forward_speed() -> float:
	return linear_velocity.dot(global_transform.basis.z)

func _physics_process(delta: float) -> void:
	var v := forward_speed()
	var speed := absf(v)
	# Less lock at speed, so the vehicle stays controllable on a touch screen.
	var lock: float = spec.steer * lerpf(1.0, 0.28, clampf(speed / 30.0, 0.0, 1.0))
	steering = move_toward(steering, steer_input * lock, delta * 1.3)
	if steering_wheel:
		steering_wheel.rotation.z = -steering / spec.steer * 2.4

	var gears := 5
	var band: float = spec.top / gears
	box_gear = clampi(int(speed / band) + 1, 1, gears)
	var in_gear := clampf((speed - band * (box_gear - 1)) / band, 0.0, 1.0)
	var target_rpm := 800.0 + throttle * 700.0
	if gear == "D" or gear == "R":
		target_rpm = maxf(target_rpm, 1100.0 + in_gear * 2600.0 * (1.0 if box_gear > 1 else 0.9))
	else:
		target_rpm = 800.0 + throttle * 3600.0
	rpm = lerpf(rpm, target_rpm, minf(1.0, delta * 6.0))

	var force := 0.0
	var fade := clampf(1.0 - speed / spec.top, 0.0, 1.0)
	if gear == "D" and v > -1.0:
		force = spec.power * throttle * (0.35 + 0.65 * fade) * (1.0 if fade > 0.02 else 0.0)
		# An automatic creeps forward once the brake is released.
		if throttle < 0.05 and speed < 1.8:
			force = spec.power * 0.10
	elif gear == "R" and v < 1.0:
		force = -spec.power * 0.6 * throttle * (1.0 if speed < 7.0 else 0.0)
		if throttle < 0.05 and speed < 1.2:
			force = -spec.power * 0.10
	if brake_pedal > 0.05:
		force = 0.0
	engine_force = force * minf(1.0, surface_grip * (spec.grip if surface_grip < 1.0 else 1.0))

	var stop: float = spec.brake * brake_pedal * surface_grip
	if gear == "P":
		stop = spec.brake
		engine_force = 0.0
	elif throttle < 0.05 and brake_pedal < 0.05 and speed > 2.0:
		stop = spec.brake * 0.02
	brake = stop

	for w in wheels:
		# Better tyres only make a difference off the tarmac.
		var grip := minf(1.0, surface_grip * (spec.grip if surface_grip < 1.0 else 1.0))
		w.wheel_friction_slip = (3.0 if w.use_as_steering else 2.8) * grip
	# Air resistance, plus the pull of mud or grass.
	if speed > 0.3:
		apply_central_force(-linear_velocity * (spec.mass * (drag / spec.grip + 0.004 + speed * 0.0002)))
