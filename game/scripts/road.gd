class_name Road
extends Node3D
## A long closed circuit: town, roundabout, market, expressway, river bridge, bad road,
## village mud and hills.

const HALF_WIDTH := 5.0
const STEP := 2.0
const CELL := 24.0
## x, height, z. Driven in this order.
const POINTS := [
	Vector3(0, 0, -100), Vector3(0, 0, 0), Vector3(0, 0, 120), Vector3(0, 0, 220),  # 0-3 town
	Vector3(30, 0, 280), Vector3(100, 0, 300), Vector3(145, 0, 300),  # 4-6
	Vector3(170, 0, 287), Vector3(195, 0, 281), Vector3(220, 0, 287), Vector3(245, 0, 300),  # 7-10 roundabout
	Vector3(290, 0, 303), Vector3(360, 0, 308), Vector3(430, 0, 300), Vector3(490, 0, 270),  # 11-14 market
	Vector3(525, 0, 205), Vector3(540, 0, 100), Vector3(545, 0, -40), Vector3(540, 0, -200),  # 15-18 expressway
	Vector3(520, 0, -320), Vector3(470, 1, -385), Vector3(395, 5, -408), Vector3(320, 5, -415),  # 19-22 bridge
	Vector3(250, 5, -406), Vector3(185, 1, -392), Vector3(120, 0, -400), Vector3(40, 0, -428),  # 23-26
	Vector3(-50, 0, -420), Vector3(-130, 0, -378), Vector3(-170, 0, -300), Vector3(-150, 0, -222),  # 27-30 village
	Vector3(-198, 0, -142), Vector3(-240, 7, -62), Vector3(-212, 13, 22), Vector3(-250, 7, 102),  # 31-34 hills
	Vector3(-222, 2, 182), Vector3(-165, 0, 228), Vector3(-105, 0, 198), Vector3(-82, 0, 100),  # 35-38
	Vector3(-80, 0, -60), Vector3(-66, 0, -142), Vector3(-36, 0, -170), Vector3(-8, 0, -146),  # 39-42
]
## Stretches, as control point numbers: [from, to, name].
const ZONES := [
	[0, 4, "town"], [4, 6, "road"], [6, 11, "roundabout"], [11, 15, "market"], [15, 20, "expressway"],
	[20, 25, "bridge"], [25, 27, "rough"], [27, 29, "village"], [29, 30, "mud"], [30, 31, "village"],
	[31, 36, "hills"], [36, 43, "town"],
]

var samples := PackedVector3Array()
var zone_of := PackedStringArray()
var point_metres := PackedFloat32Array()
var _grid := {}

func _ready() -> void:
	_sample()
	_build_road()
	_build_ground()
	_build_scenery()

func length() -> float:
	return samples.size() * STEP

func _sample() -> void:
	var curve := Curve3D.new()
	var n := POINTS.size()
	var offsets := PackedFloat32Array()
	for i in n + 1:
		var p: Vector3 = POINTS[i % n]
		var prev: Vector3 = POINTS[(i - 1 + n) % n]
		var next: Vector3 = POINTS[(i + 1) % n]
		# Handle length follows the shorter neighbour, so uneven spacing never makes loops.
		var tangent: Vector3 = (next - prev).normalized() * minf(p.distance_to(prev), p.distance_to(next)) * 0.36
		curve.add_point(p, -tangent, tangent)
	var total := curve.get_baked_length()
	var count := int(total / STEP)
	for i in count:
		samples.append(curve.sample_baked(total * i / count, true))
	for i in count:
		var cell := _cell(samples[i])
		if not _grid.has(cell):
			_grid[cell] = []
		_grid[cell].append(i)
	for p in POINTS:
		point_metres.append(nearest(p) * STEP)
	point_metres.append(count * STEP)
	point_metres[0] = 0.0
	zone_of.resize(count)
	for z in ZONES:
		for i in range(int(point_metres[z[0]] / STEP), int(point_metres[z[1]] / STEP)):
			zone_of[i] = z[2]

func zone(i: int) -> String:
	return zone_of[posmod(i, samples.size())]

## What the tyres are on: asphalt, rough or mud.
func surface(i: int) -> String:
	var z := zone(i)
	return z if z == "rough" or z == "mud" else "asphalt"

func index_at(metres: float) -> int:
	return posmod(int(metres / STEP), samples.size())

func _cell(p: Vector3) -> Vector2i:
	return Vector2i(floori(p.x / CELL), floori(p.z / CELL))

func side(i: int) -> Vector3:
	var n := samples.size()
	var d := samples[(i + 1) % n] - samples[(i - 1 + n) % n]
	return Vector3(d.z, 0, -d.x).normalized()

func _height(i: int, across: float) -> float:
	var y := samples[i].y + 0.02
	if surface(i) == "rough":
		y += 0.07 * sin(i * 2.3 + across * 3.1) * sin(i * 0.9 - across * 1.7) + 0.02
	return y

func nearest(p: Vector3) -> int:
	var at := _cell(p)
	var best := -1
	var best_d := INF
	var found_ring := -1
	for ring in 12:
		for dx in range(-ring, ring + 1):
			for dz in range(-ring, ring + 1):
				if maxi(absi(dx), absi(dz)) != ring:
					continue
				for i: int in _grid.get(at + Vector2i(dx, dz), []):
					var d := Vector2(samples[i].x - p.x, samples[i].z - p.z).length_squared()
					if d < best_d:
						best_d = d
						best = i
		if best >= 0 and found_ring < 0:
			found_ring = ring
		if found_ring >= 0 and ring > found_ring:
			return best
	if best >= 0:
		return best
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
	for start in range(0, samples.size(), 60):
		_build_chunk(start, mini(start + 60, samples.size()))

func _build_chunk(first: int, last: int) -> void:
	var road := SurfaceTool.new()
	road.begin(Mesh.PRIMITIVE_TRIANGLES)
	var paint := SurfaceTool.new()
	paint.begin(Mesh.PRIMITIVE_TRIANGLES)
	var colors := {"asphalt": Color("3b3e44"), "rough": Color("55504a"), "mud": Color("6e4a2a")}
	var n := samples.size()
	const LANES := 8
	for i in range(first, last):
		var j := (i + 1) % n
		var kind := surface(i)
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
		# Embankment down to the ground. The bridge stands on pillars instead.
		for s: float in ([] if zone(i) == "bridge" and samples[i].y > 2.0 else [-1.0, 1.0]):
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
	var centre := Vector3(150, 0, -60)
	var body := StaticBody3D.new()
	var shape := CollisionShape3D.new()
	var box := BoxShape3D.new()
	box.size = Vector3(2400, 1, 2400)
	shape.shape = box
	shape.position = centre + Vector3.DOWN * 0.55
	body.add_child(shape)
	add_child(body)
	var mesh := MeshInstance3D.new()
	var plane := PlaneMesh.new()
	plane.size = Vector2(2400, 2400)
	mesh.mesh = plane
	mesh.material_override = material(Color("6f8a44"))
	mesh.position = centre + Vector3.DOWN * 0.06
	add_child(mesh)

func _clear_of_road(p: Vector3, gap: float) -> bool:
	var s := samples[nearest(p)]
	return Vector2(s.x - p.x, s.z - p.z).length() >= gap

## Many copies of one mesh, in blocks so that far ones are not drawn.
func _scatter(mesh: Mesh, places: Array[Transform3D], color: Color) -> void:
	var blocks := {}
	for t in places:
		var key := Vector2i(floori(t.origin.x / 160.0), floori(t.origin.z / 160.0))
		if not blocks.has(key):
			blocks[key] = []
		blocks[key].append(t)
	var paint := material(color)
	for key in blocks:
		var many := MultiMesh.new()
		many.transform_format = MultiMesh.TRANSFORM_3D
		many.mesh = mesh
		many.instance_count = blocks[key].size()
		for i in blocks[key].size():
			many.set_instance_transform(i, blocks[key][i])
		var node := MultiMeshInstance3D.new()
		node.multimesh = many
		node.material_override = paint
		add_child(node)

## A solid thing at the roadside. Hitting it counts against the driver.
func _wall(size: Vector3, at: Vector3, yaw: float) -> void:
	var body := StaticBody3D.new()
	body.add_to_group("hazard")
	var shape := CollisionShape3D.new()
	var box := BoxShape3D.new()
	box.size = size
	shape.shape = box
	body.position = at
	body.rotation.y = yaw
	body.add_child(shape)
	add_child(body)

func _piece(size: Vector3, at: Vector3, color: Color, yaw := 0.0) -> void:
	var mesh := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = size
	mesh.mesh = box
	mesh.material_override = material(color)
	mesh.position = at
	mesh.rotation.y = yaw
	mesh.visibility_range_end = 350.0
	add_child(mesh)

func yaw_at(i: int) -> float:
	var s := side(i)
	return atan2(-s.z, s.x)

## Your own houses (models/custom/houses/house1.glb ...) are used when present.
func _house_scenes() -> Array:
	var mine := []
	for k in range(1, 25):
		var path := "res://models/custom/houses/house%d.glb" % k
		if ResourceLoader.exists(path):
			mine.append([load(path), true])
	if not mine.is_empty():
		return mine
	var names := ["small-a", "small-b", "small-c", "small-d", "garage"]
	return names.map(func(n: String): return [load("res://models/city/building-%s.glb" % n), false])

func _house(entry: Array, at: Vector3, yaw: float) -> void:
	var house: Node3D = entry[0].instantiate()
	if entry[1]:
		Models.fit(house, 8.0)
		var holder := Node3D.new()
		holder.add_child(house)
		house = holder
	else:
		house.scale = Vector3.ONE * 7.0
	house.position = at
	house.rotation.y = yaw
	for m: GeometryInstance3D in house.find_children("*", "GeometryInstance3D", true, false):
		m.visibility_range_end = 320.0
	add_child(house)
	_wall(Vector3(6.4, 6.0, 6.4), at + Vector3.UP * 3.0, yaw)

func _build_scenery() -> void:
	var rng := RandomNumberGenerator.new()
	rng.seed = 7
	var n := samples.size()
	var trunks: Array[Transform3D] = []
	var crowns: Array[Transform3D] = []
	var posts: Array[Transform3D] = []
	var heads: Array[Transform3D] = []
	var rails: Array[Transform3D] = []
	var houses := _house_scenes()
	var canopy := [Color("d9472b"), Color("1f6fb2"), Color("e3a008"), Color("2f8f4e")]
	for i in n:
		var here := zone(i)
		var out := side(i)
		var p := samples[i]
		# Trees: thick on the hills and by the village, thin elsewhere.
		var trees := 3 if here == "hills" else (2 if here in ["village", "mud", "rough"] else 1)
		for k in trees:
			if rng.randf() < 0.55:
				var s: float = -1.0 if rng.randf() < 0.5 else 1.0
				var at := p + out * s * rng.randf_range(20.0 if here == "town" else 11.0, 60.0)
				at.y = 0.0
				if _clear_of_road(at, 11.0 + p.y * 1.6):
					var size := rng.randf_range(0.8, 1.5)
					trunks.append(Transform3D(Basis().scaled(Vector3.ONE * size), at + Vector3.UP * 1.2 * size))
					crowns.append(Transform3D(Basis().scaled(Vector3(size, size * 1.2, size)), at + Vector3.UP * 3.4 * size))
		if here in ["town", "market"] and i % (7 if here == "town" else 11) == 3:
			for s: float in [-1.0, 1.0]:
				var at := p + out * s * rng.randf_range(13.0, 17.0)
				if _clear_of_road(at, 11.5):
					_house(houses[rng.randi() % houses.size()], at, atan2(-out.x * s, -out.z * s))
		if here == "market" and i % 4 == 1:
			for s: float in [-1.0, 1.0]:
				var at := p + out * s * 7.6
				if _clear_of_road(at, 7.0):
					var yaw := yaw_at(i)
					_piece(Vector3(1.6, 0.9, 2.4), at + Vector3.UP * 0.45, Color("8a5a33"), yaw)
					_piece(Vector3(2.4, 0.15, 3.0), at + Vector3.UP * 2.5, canopy[rng.randi() % 4], yaw)
					_piece(Vector3(0.5, 0.35, 0.5), at + Vector3.UP * 1.08, canopy[rng.randi() % 4], yaw)
					_piece(Vector3(0.1, 1.6, 0.1), at + Vector3.UP * 1.7, Color("5b4634"), yaw)
					_wall(Vector3(1.6, 1.2, 2.4), at + Vector3.UP * 0.6, yaw)
		if here in ["village", "mud"] and i % 13 == 5:
			var s: float = -1.0 if rng.randf() < 0.5 else 1.0
			var at := p + out * s * rng.randf_range(12.0, 20.0)
			if _clear_of_road(at, 11.0):
				_hut(at, rng.randf_range(0.0, TAU), rng)
		if here == "bridge" and p.y > 2.0:
			for s: float in [-1.0, 1.0]:
				var at := p + out * s * (HALF_WIDTH + 0.25)
				rails.append(Transform3D(Basis(Vector3.UP, yaw_at(i)), at + Vector3.UP * 0.9))
				_wall(Vector3(0.25, 1.1, STEP + 0.3), at + Vector3.UP * 0.55, yaw_at(i))
			if i % 10 == 0:
				_piece(Vector3(HALF_WIDTH * 2.0, p.y, 1.6), Vector3(p.x, p.y / 2.0 - 0.3, p.z), Color("9b9a94"), yaw_at(i))
		elif here == "expressway":
			if i % 2 == 0:
				for s: float in [-1.0, 1.0]:
					rails.append(Transform3D(Basis(Vector3.UP, yaw_at(i)), p + out * s * (HALF_WIDTH + 1.6) + Vector3.UP * 0.55))
		if i % 18 == 0 and here in ["town", "road", "market", "roundabout", "expressway"]:
			var at := p + out * (HALF_WIDTH + 0.9)
			posts.append(Transform3D(Basis(), at + Vector3.UP * 2.5))
			heads.append(Transform3D(Basis(), at + Vector3.UP * 5.0))
			_wall(Vector3(0.18, 5.0, 0.18), at + Vector3.UP * 2.5, 0.0)
	var trunk := CylinderMesh.new()
	trunk.top_radius = 0.18
	trunk.bottom_radius = 0.28
	trunk.height = 2.4
	trunk.radial_segments = 6
	var crown := SphereMesh.new()
	crown.radius = 1.6
	crown.height = 3.0
	crown.radial_segments = 8
	crown.rings = 4
	var post := BoxMesh.new()
	post.size = Vector3(0.18, 5.0, 0.18)
	var head := BoxMesh.new()
	head.size = Vector3(0.5, 0.2, 0.5)
	var rail := BoxMesh.new()
	rail.size = Vector3(0.14, 0.3, STEP * 1.9)
	_scatter(trunk, trunks, Color("6b4a2f"))
	_scatter(crown, crowns, Color("3f6b33"))
	_scatter(post, posts, Color("555b63"))
	_scatter(head, heads, Color("f7e7a1"))
	_scatter(rail, rails, Color("c9ced6"))
	_river()
	_roundabout()

func _hut(at: Vector3, yaw: float, rng: RandomNumberGenerator) -> void:
	var walls := [Color("b5794a"), Color("c8a27a"), Color("a85f3d")]
	_piece(Vector3(4.2, 2.6, 3.4), at + Vector3.UP * 1.3, walls[rng.randi() % 3], yaw)
	var roof := MeshInstance3D.new()
	var prism := PrismMesh.new()
	prism.size = Vector3(5.0, 1.5, 4.2)
	roof.mesh = prism
	roof.material_override = material(Color("7d5a3a") if rng.randf() < 0.5 else Color("8d9299"))
	roof.position = at + Vector3.UP * 3.35
	roof.rotation.y = yaw
	roof.visibility_range_end = 350.0
	add_child(roof)
	_wall(Vector3(4.2, 2.6, 3.4), at + Vector3.UP * 1.3, yaw)

func _river() -> void:
	var middle := samples[index_at(point_metres[22])]
	_piece_always(Vector3(70, 0.08, 260), Vector3(middle.x, -0.01, middle.z), Color("2f6f9f"))

func _piece_always(size: Vector3, at: Vector3, color: Color) -> void:
	var mesh := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = size
	mesh.mesh = box
	mesh.material_override = material(color, 0.15)
	mesh.position = at
	add_child(mesh)

## The island the road bends round.
func _roundabout() -> void:
	var centre := Vector3(195, 0, 300)
	for ring in [[13.0, 0.5, Color("d7d9d4")], [12.4, 0.56, Color("57803a")], [2.0, 3.0, Color("9b9a94")]]:
		var mesh := MeshInstance3D.new()
		var disc := CylinderMesh.new()
		disc.top_radius = ring[0]
		disc.bottom_radius = ring[0]
		disc.height = ring[1]
		mesh.mesh = disc
		mesh.material_override = material(ring[2])
		mesh.position = centre + Vector3.UP * ring[1] / 2.0
		add_child(mesh)
	var body := StaticBody3D.new()
	body.add_to_group("hazard")
	var shape := CollisionShape3D.new()
	var cylinder := CylinderShape3D.new()
	cylinder.radius = 13.0
	cylinder.height = 1.0
	shape.shape = cylinder
	body.position = centre + Vector3.UP * 0.5
	body.add_child(shape)
	add_child(body)
