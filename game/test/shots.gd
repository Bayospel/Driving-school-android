extends SceneTree
var out := OS.get_environment("SHOTS")
var main: Node3D

func _init() -> void:
	run()

func shot(name: String) -> void:
	RenderingServer.render_loop_enabled = true  # needs --fixed-fps
	for i in 5:
		await process_frame
	root.get_texture().get_image().save_png(out + "/" + name + ".png")
	RenderingServer.render_loop_enabled = false

func wait(frames: int) -> void:
	for i in frames:
		await physics_frame

func place(metres: float) -> void:
	main.car.global_transform = main.road.spawn(main.road.index_at(metres), 0.5)
	main.car.linear_velocity = Vector3.ZERO
	await wait(40)
	main._place_camera(1.0)

func run() -> void:
	main = load("res://main.tscn").instantiate()
	main.save.path = "user://shots.json"
	root.add_child(main)
	await process_frame
	main.save.coins = 850
	main.save.stars = {}
	for i in 9:
		main.save.stars[str(i)] = 3
	main.menus.missions()
	await shot("missions")
	for item in [[6, "passenger", 136], [7, "market", 712], [9, "expressway", 1035], [10, "bridge", 1740],
			[12, "village", 2205], [13, "hills", 2640], [14, "rain", 70], [5, "roundabout", 505], [19, "town", 330]]:
		main.start(item[0])
		await wait(30)
		await place(item[2])
		await shot(item[1])
	DirAccess.remove_absolute("user://shots.json")
	quit()
