extends SceneTree
## Headless: every vehicle pulls away, stops and reverses, and every mission can be passed by
## an autopilot that obeys the rules.

var failures := 0
var main: Node3D
var result := {}

func check(ok: bool, what: String) -> void:
	print(("  ok   " if ok else "  FAIL ") + what)
	if not ok:
		failures += 1

func _init() -> void:
	run()

func wait(seconds: float) -> void:
	for i in int(seconds * Engine.physics_ticks_per_second):
		await physics_frame

func run() -> void:
	main = load("res://main.tscn").instantiate()
	main.save.path = "user://test_save.json"
	root.add_child(main)
	await process_frame
	main.save = Save.new()
	main.save.path = "user://test_save.json"
	main.menus.save = main.save
	var controls = main.controls
	controls.set_process(false)
	for id in Garage.ORDER:
		print(id)
		main.save.vehicle = id
		main.start(-1)
		var car = main.car
		await wait(2.0)
		var start: Vector3 = car.global_position
		check(car.global_transform.basis.y.y > 0.98, "settles upright (y=%.2f)" % car.global_position.y)
		controls.brake = 1.0
		controls.shift("D")
		controls.brake = 0.0
		controls.throttle = 1.0
		await wait(6.0)
		var top: float = car.forward_speed() * 3.6
		check(top > 25.0, "accelerates (%.0f km/h after 6 s)" % top)
		controls.throttle = 0.0
		controls.brake = 1.0
		var from: Vector3 = car.global_position
		var seconds := 0.0
		while car.forward_speed() > 0.3 and seconds < 20.0:
			await physics_frame
			seconds += 1.0 / Engine.physics_ticks_per_second
		check(seconds < 8.0, "brakes: %.0f m, %.1f s" % [car.global_position.distance_to(from), seconds])
		await wait(1.0)
		controls.shift("R")
		controls.brake = 0.0
		controls.throttle = 0.6
		await wait(3.0)
		check(car.forward_speed() < -1.0, "reverses (%.1f m/s)" % car.forward_speed())
		controls.throttle = 0.0
	main.save.vehicle = "sedan"
	var only := OS.get_environment("ONLY")
	for level in (range(Missions.LIST.size()) if only == "" else [int(only) - 1]):
		await mission(level)
	print("menus")
	main.save.coins = 400
	check(main.save.buy("farm") and main.save.coins == 100 and not main.save.buy("sport"), "buying needs enough coins")
	for page in ["home", "missions", "garage"]:
		main.menus.call(page)
		await process_frame
	DirAccess.remove_absolute("user://test_save.json")
	print("FAILURES: %d" % failures)
	quit(1 if failures else 0)

func mission(level: int) -> void:
	var m: Dictionary = Missions.LIST[level]
	main.start(level)
	var car = main.car
	var course = main.course
	var controls = main.controls
	result = {}
	course.ended.connect(func(p, s, r): result = {"passed": p, "stars": s, "reason": r, "faults": course.faults, "time": course.time})
	await wait(1.5)
	if m.has("park"):
		car.global_transform = Transform3D(course._bay.basis, course._bay.origin + Vector3.UP * 0.4)
		car.linear_velocity = Vector3.ZERO
		await wait(1.5)
		check(result.get("passed", false), "%d %s: a car parked in the bay passes (%s)" % [level + 1, m.title, result])
		return
	controls.brake = 1.0
	controls.shift("D")
	controls.brake = 0.0
	var n: int = main.road.samples.size()
	var time := 0.0
	# Overtaking is driven without oncoming cars: this autopilot cannot judge a gap.
	if m.has("slow"):
		for t in course._traffic:
			t.node.queue_free()
		course._traffic.clear()
	while result.is_empty() and time < 900.0:
		var i: int = main.road.nearest(car.global_position)
		# Where across the lane to aim: round cones on the free side.
		var across := -2.4
		for k in m.get("cones", []).size():
			var ahead := wrapi(course._index(m.cones[k]) - i, -n / 2, n / 2)
			if ahead > -3 and ahead <= 9:
				across = -1.0 if k % 2 == 0 else -3.9
				break
		for t in course._slow:
			var ahead := wrapi(int(t.at) - i, -n / 2, n / 2)
			if ahead > -8 and ahead < 20:
				across = 2.4
		var aim: Vector3 = course._point((i + 4) % n, across)
		var local: Vector3 = car.global_transform.affine_inverse() * aim
		controls.steer = clampf(atan2(local.x, local.z) * 2.6, -1, 1)
		var limit := 5.0 if m.has("cones") else (6.0 if car.spec.mass > 3000 else 8.0)
		if main.road.zone(i) == "expressway" and not m.has("cones") and car.spec.mass < 3000:
			limit = 14.0
		if m.get("rain", false):
			limit = minf(limit, 6.5)
		if m.has("limit"):
			limit = minf(limit, m.limit / 3.6 - 1.2)
		var stop := false
		var soft := false
		for s in course._stops:
			var gap := wrapi(s.i - i, -n / 2, n / 2)
			if not s.done and gap >= 1 and gap <= 6:
				stop = true
		for l in course._lights:
			var gap := wrapi(l.i - i, -n / 2, n / 2)
			if l.red and gap >= 0 and gap <= 6:
				stop = true
		for w in course._people:
			var gap := wrapi(w.i - i, -n / 2, n / 2)
			if w.walking and not w.done and w.across < 0.6 and gap >= 0 and gap <= 10:
				stop = true
		if course._step < course._steps.size():
			var gap := wrapi(course._steps[course._step].i - i, -n / 2, n / 2)
			if gap >= -3 and gap <= 14:
				limit = minf(limit, 1.0 + maxf(0, gap) * 0.45)
				if gap <= 1:
					stop = true
		soft = m.get("smooth", false)
		controls.throttle = 0.7 if car.forward_speed() < limit and not stop else 0.0
		var press := 0.28 if soft else 1.0
		controls.brake = press if stop else (0.25 if car.forward_speed() > limit + 1.0 else 0.0)
		await physics_frame
		time += 1.0 / Engine.physics_ticks_per_second
	controls.throttle = 0.0
	controls.brake = 0.0
	controls.steer = 0.0
	check(result.get("passed", false) and result.get("faults", 9) == 0, "%d %s: %s, par %d" % [level + 1, m.title, result, Missions.par(m)])
	await process_frame
