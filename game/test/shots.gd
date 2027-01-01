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

func run() -> void:
	main = load("res://main.tscn").instantiate()
	main.save.path = "user://shots.json"
	root.add_child(main)
	await process_frame
	main.save.coins = 850
	main.save.stars = {"0": 3, "1": 2, "2": 1}
	main.menus.home("Daily bonus: +50 coins")
	await shot("home")
	main.menus.missions()
	await shot("missions")
	main.menus.garage()
	await shot("garage")
	for item in [[0, "gate", "sedan"], [3, "cones", "farm"], [5, "park", "offroad"], [10, "night", "sport"], [1, "inside", "sedan"]]:
		main.save.vehicle = item[2]
		main.start(item[0])
		await wait(70)
		if item[1] == "inside":
			main.inside = true
			main._place_camera(1.0)
		await shot(item[1])
	DirAccess.remove_absolute("user://shots.json")
	quit()
