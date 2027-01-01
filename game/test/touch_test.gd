extends SceneTree
## Two fingers at once: one turns the wheel while the other holds gas.

func _init() -> void:
	run()

func touch(c: Control, index: int, at: Vector2, down: bool) -> void:
	var e := InputEventScreenTouch.new()
	e.index = index
	e.position = at
	e.pressed = down
	c._input(e)

func run() -> void:
	var main: Node3D = load("res://main.tscn").instantiate()
	root.add_child(main)
	await process_frame
	main.save = Save.new(); main.save.path = "user://t.json"; main.start(-1)
	await process_frame
	var c = main.controls
	var r: Dictionary = c.rects()
	touch(c, 0, r.brake.get_center(), true)
	for i in 40:
		await process_frame
	c.brake = 1.0
	touch(c, 1, r.gear_D.get_center(), true)
	touch(c, 1, r.gear_D.get_center(), false)
	touch(c, 0, r.brake.get_center(), false)
	var centre: Vector2 = c.wheel_centre()
	touch(c, 0, centre + Vector2(0, -130), true)
	var drag := InputEventScreenDrag.new()
	drag.index = 0
	drag.position = centre + Vector2(130, 0)
	c._input(drag)
	touch(c, 1, r.gas.get_center(), true)
	for i in 60:
		await process_frame
	var ok: bool = c.gear == "D" and c.throttle > 0.9 and c.steer < -0.5 and c.brake < 0.1
	print("gear %s gas %.1f steer %.2f: %s" % [c.gear, c.throttle, c.steer, "ok" if ok else "FAIL"])
	quit(0 if ok else 1)
