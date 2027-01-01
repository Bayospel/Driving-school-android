class_name Road
extends Node3D
## A closed practice circuit: town street, bends, a hill, broken road and mud.

const HALF_WIDTH := 5.0
const STEP := 2.0
## x, height, z. Driven in this order.
const POINTS := [
	Vector3(0, 0, -40), Vector3(0, 0, 60), Vector3(10, 0, 110), Vector3(55, 0, 135),
	Vector3(100, 0, 110), Vector3(95, 0, 60), Vector3(130, 0, 20), Vector3(175, 3, -10),
	Vector3(180, 7, -65), Vector3(160, 3, -120), Vector3(110, 0, -140), Vector3(50, 0, -135),
	Vector3(10, 0, -100),
]

var samples := PackedVector3Array()

## Surface by position round the lap, 0 to 1.
static func surface_at(t: float) -> String:
	if t > 0.70 and t < 0.80:
		return "rough"
	if t > 0.83 and t < 0.91:
		return "mud"
	return "asphalt"

func _ready() -> void:
	_sample()
	_build_road()
	_build_ground()
	_build_scenery()

func _sample() -> void:
	var curve := Curve3D.new()
	var n := POINTS.size()
	for i in n + 1:
		var p: Vector3 = POINTS[i % n]
		var tangent: Vector3 = (POINTS[(i + 1) % n] - POINTS[(i - 1 + n) % n]) / 6.0
		curve.add_point(p, -tangent, tangent)
	var length := curve.get_baked_length()
	var count := int(length / STEP)
	for i in count:
		samples.append(curve.sample_baked(length * i / count, true))

func side(i: int) -> Vector3:
	var n := samples.size()
	var d := samples[(i + 1) % n] - samples[(i - 1 + n) % n]
	return Vector3(d.z, 0, -d.x).normalized()

func _height(i: int, across: float) -> float:
	var y := samples[i].y + 0.02
	if surface_at(float(i) / samples.size()) == "rough":
		y += 0.07 * sin(i * 2.3 + across * 3.1) * sin(i * 0.9 - across * 1.7) + 0.02
	return y

func nearest(p: Vector3) -> int:
	var best := 0
	var best_d := INF
	for i in samples.size():
		var d := Vector2(samples[i].x - p.x, samples[i].z - p.z).length_squared()
		if d < best_d:
			best_d = d
			best = i
	return best

## Where a vehicle should be put down at sample i.
func spawn(i: int, lift: float) -> Transform3D:
	var n := samples.size()
	var forward := (samples[(i + 1) % n] - samples[i]).normalized()
	var basis := Basis.looking_at(forward, Vector3.UP, true)
	return Transform3D(basis, samples[i] + Vector3.UP * lift - side(i) * 2.4)

static func material(color: Color, rough := 0.9) -> StandardMaterial3D:
	var m := StandardMaterial3D.new()
	m.albedo_color = color
	m.roughness = rough
	m.cull_mode = BaseMaterial3D.CULL_DISABLED
	return m

func _quad(st: SurfaceTool, a: Vector3, b: Vector3, c: Vector3, d: Vector3, color: Color, far := Color.TRANSPARENT, ab := Color.TRANSPARENT, cd := Color.TRANSPARENT) -> void:
	# One colour, or one per corner: a, b, c, d.
	var colors := [color, color, color, color] if far == Color.TRANSPARENT else [color, ab, cd, far]
	var corners := [a, b, c, d]
	for k in [0, 1, 2, 1, 3, 2]:
		st.set_color(colors[k])
		st.add_vertex(corners[k])

func _shade(kind: String, base: Color, i: int, k: int) -> Color:
	if kind == "asphalt":
		return base
	var grain := fposmod(sin(i * 12.9898 + k * 78.233) * 43758.5453, 1.0)
	return base.darkened(grain * grain * 0.35)

func _commit(st: SurfaceTool, solid: bool) -> void:
	st.generate_normals()
	var mesh := MeshInstance3D.new()
	mesh.mesh = st.commit()
	var m := material(Color.WHITE)
	m.vertex_color_use_as_albedo = true
	mesh.material_override = m
	add_child(mesh)
	if solid:
		var body := StaticBody3D.new()
		var shape := CollisionShape3D.new()
		var trimesh := mesh.mesh.create_trimesh_shape()
		trimesh.backface_collision = true
		shape.shape = trimesh
		body.add_child(shape)
		add_child(body)

func _build_road() -> void:
	var road := SurfaceTool.new()
	road.begin(Mesh.PRIMITIVE_TRIANGLES)
	var paint := SurfaceTool.new()
	paint.begin(Mesh.PRIMITIVE_TRIANGLES)
	var colors := {"asphalt": Color("3b3e44"), "rough": Color("55504a"), "mud": Color("6e4a2a")}
	var n := samples.size()
	const LANES := 8
	for i in n:
		var j := (i + 1) % n
		var kind := surface_at(float(i) / n)
		for k in LANES:
			var a0 := lerpf(-HALF_WIDTH, HALF_WIDTH, float(k) / LANES)
			var a1 := lerpf(-HALF_WIDTH, HALF_WIDTH, float(k + 1) / LANES)
			var base: Color = colors[kind]
			var p := func(s: int, across: float) -> Vector3:
				var at := samples[s] + side(s) * across
				at.y = _height(s, across)
				return at
			_quad(road, p.call(i, a0), p.call(i, a1), p.call(j, a0), p.call(j, a1), _shade(kind, base, i, k),
				_shade(kind, base, j, k + 1), _shade(kind, base, i, k + 1), _shade(kind, base, j, k))
		# Embankment down to the ground.
		for s: float in [-1.0, 1.0]:
			var top0 := samples[i] + side(i) * HALF_WIDTH * s
			var top1 := samples[j] + side(j) * HALF_WIDTH * s
			var low0 := samples[i] + side(i) * (HALF_WIDTH + 1.5 + samples[i].y * 1.6) * s
			var low1 := samples[j] + side(j) * (HALF_WIDTH + 1.5 + samples[j].y * 1.6) * s
			top0.y = samples[i].y + 0.01
			top1.y = samples[j].y + 0.01
			low0.y = -0.05
			low1.y = -0.05
			_quad(road, top0, low0, top1, low1, Color("7c8f4c"))
		if kind == "asphalt":
			var lines := [[-HALF_WIDTH + 0.35, Color("e8e8e2")], [HALF_WIDTH - 0.35, Color("e8e8e2")]]
			if i % 4 < 2:
				lines.append([0.0, Color("f2c230")])
			for line in lines:
				var up := Vector3.UP * 0.035
				var at: float = line[0]
				_quad(paint, samples[i] + side(i) * (at - 0.09) + up, samples[i] + side(i) * (at + 0.09) + up,
					samples[j] + side(j) * (at - 0.09) + up, samples[j] + side(j) * (at + 0.09) + up, line[1])
	_commit(road, true)
	_commit(paint, false)

func _build_ground() -> void:
	var body := StaticBody3D.new()
	var shape := CollisionShape3D.new()
	var box := BoxShape3D.new()
	box.size = Vector3(800, 1, 800)
	shape.shape = box
	shape.position = Vector3(80, -0.55, 0)
	body.add_child(shape)
	add_child(body)
	var mesh := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(800, 800)
	mesh.mesh = plane
	mesh.material_override = material(Color("6f8a44"))
	mesh.position = Vector3(80, -0.06, 0)
	add_child(mesh)

func _clear_of_road(p: Vector3, gap: float) -> bool:
	for s in samples:
		if Vector2(s.x - p.x, s.z - p.z).length() < gap:
			return false
	return true

func _scatter(mesh: Mesh, places: Array[Transform3D], color: Color) -> void:
	var many := MultiMesh.new()
	many.transform_format = MultiMesh.TRANSFORM_3D
	many.mesh = mesh
	many.instance_count = places.size()
	for i in places.size():
		many.set_instance_transform(i, places[i])
	var node := MultiMeshInstance3D.new()
	node.multimesh = many
	node.material_override = material(color)
	add_child(node)

func _box(size: Vector3, at: Vector3, color: Color, solid := true) -> void:
	var mesh := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = size
	mesh.mesh = box
	mesh.material_override = material(color)
	mesh.position = at
	add_child(mesh)
	if solid:
		var body := StaticBody3D.new()
		var shape := CollisionShape3D.new()
		var b := BoxShape3D.new()
		b.size = size
		body.add_to_group("hazard")
		shape.shape = b
		body.position = at
		body.add_child(shape)
		add_child(body)

func _build_scenery() -> void:
	var rng := RandomNumberGenerator.new()
	rng.seed = 7
	var trunks: Array[Transform3D] = []
	var crowns: Array[Transform3D] = []
	for i in 900:
		var p := Vector3(rng.randf_range(-90, 260), 0, rng.randf_range(-220, 220))
		if not _clear_of_road(p, 13.0):
			continue
		var s := rng.randf_range(0.8, 1.5)
		trunks.append(Transform3D(Basis().scaled(Vector3(s, s, s)), p + Vector3.UP * 1.2 * s))
		crowns.append(Transform3D(Basis().scaled(Vector3(s, s * 1.2, s)), p + Vector3.UP * 3.4 * s))
	var trunk := CylinderMesh.new()
	trunk.top_radius = 0.18
	trunk.bottom_radius = 0.28
	trunk.height = 2.4
	var crown := SphereMesh.new()
	crown.radius = 1.6
	crown.height = 3.0
	crown.radial_segments = 10
	crown.rings = 5
	_scatter(trunk, trunks, Color("6b4a2f"))
	_scatter(crown, crowns, Color("3f6b33"))
	var names := ["small-a", "small-b", "small-c", "small-d", "garage"]
	var scenes := names.map(func(n: String): return load("res://models/city/building-%s.glb" % n))
	for i in range(4, samples.size() / 4, 7):
		for s: float in [-1.0, 1.0]:
			var at := samples[i] + side(i) * s * rng.randf_range(13, 17)
			if not _clear_of_road(at, 11.0):
				continue
			var house: Node3D = scenes[rng.randi() % scenes.size()].instantiate()
			house.position = at
			house.scale = Vector3.ONE * 7.0
			house.rotation.y = atan2(-side(i).x * s, -side(i).z * s)
			add_child(house)
			var body := StaticBody3D.new()
			body.add_to_group("hazard")
			var shape := CollisionShape3D.new()
			var box := BoxShape3D.new()
			box.size = Vector3(6.4, 6.0, 6.4)
			shape.shape = box
			body.position = at + Vector3.UP * 3.0
			body.rotation.y = house.rotation.y
			body.add_child(shape)
			add_child(body)
	# Street lamps along the whole lap.
	for i in range(0, samples.size(), 16):
		var at := samples[i] + side(i) * (HALF_WIDTH + 0.9)
		_box(Vector3(0.18, 5.0, 0.18), at + Vector3.UP * 2.5, Color("555b63"))
		_box(Vector3(0.5, 0.2, 0.5), at + Vector3.UP * 5.0, Color("f7e7a1"), false)
