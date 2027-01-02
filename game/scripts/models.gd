class_name Models
## Sizes any GLB to fit the game, whatever units it was made in.

static func bounds(node: Node3D) -> AABB:
	var out := AABB()
	var first := true
	for m: MeshInstance3D in node.find_children("*", "MeshInstance3D", true, false):
		var t := m.transform
		var p := m.get_parent()
		while p != node and p is Node3D:
			t = p.transform * t
			p = p.get_parent()
		var box := t * m.get_aabb()
		out = box if first else out.merge(box)
		first = false
	return out

## Scales so the longer ground side is `metres`, sits it on y = 0 and centres it.
static func fit(node: Node3D, metres: float) -> void:
	var box := bounds(node)
	var longest := maxf(box.size.x, box.size.z)
	if longest <= 0.001:
		return
	var s := metres / longest
	node.scale = Vector3.ONE * s
	var c := box.get_center()
	node.position = Vector3(-c.x, -box.position.y, -c.z) * s

## Scales to `metres` tall and stands it on y = 0, for people.
static func stand(node: Node3D, metres: float) -> void:
	var box := bounds(node)
	if box.size.y <= 0.001:
		return
	var s := metres / box.size.y
	node.scale = Vector3.ONE * s
	var c := box.get_center()
	node.position = Vector3(-c.x, -box.position.y, -c.z) * s
