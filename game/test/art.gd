extends SceneTree
## Renders the two pictures the student app uses.
var out := OS.get_environment("SHOTS")

func _init() -> void:
	run()

func run() -> void:
	var main: Node3D = load("res://main.tscn").instantiate()
	main.save.path = "user://art.json"
	root.add_child(main)
	await process_frame
	main.start(1)
	for i in 60:
		await physics_frame
	main.controls.visible = false
	main.set_process(false)
	# The road ahead, seen from above, for the 3D Lab picture.
	var t: Transform3D = main.car.global_transform
	main.camera.fov = 42
	main.camera.look_at_from_position(t.origin + Vector3(-22, 26, -16), t.origin + Vector3(0, 0, 14))
	for i in 5:
		await process_frame
	root.get_texture().get_image().save_png(out + "/lab.png")
	# The training car alone on a clear background.
	var view := SubViewport.new()
	view.size = Vector2i(900, 560)
	view.transparent_bg = true
	view.own_world_3d = true
	view.msaa_3d = Viewport.MSAA_4X
	view.render_target_update_mode = SubViewport.UPDATE_ALWAYS
	root.add_child(view)
	var model: Node3D = load("res://models/vehicles/vehicle-truck-purple.glb").instantiate()
	view.add_child(model)
	var white := Road.material(Color("f4f5f7"), 0.35)
	model.find_child("body", true, false).material_override = white
	var sign := MeshInstance3D.new()
	var box := BoxMesh.new()
	box.size = Vector3(0.62, 0.26, 0.12)
	sign.mesh = box
	sign.material_override = Road.material(Color("ffc010"))
	sign.position = Vector3(0, 1.44, -0.05)
	view.add_child(sign)
	for z: float in [0.0]:
		var label := Label3D.new()
		label.text = "E&U  L"
		label.font = preload("res://font.ttf")
		label.font_size = 64
		label.pixel_size = 0.0026
		label.modulate = Color("00265f")
		label.outline_size = 0
		label.position = Vector3(0, 1.44, 0.02)
		view.add_child(label)
	var cam := Camera3D.new()
	view.add_child(cam)
	cam.fov = 30
	cam.look_at_from_position(Vector3(3.9, 2.4, 4.6), Vector3(0, 0.62, 0))
	var env := Environment.new()
	env.background_mode = Environment.BG_CLEAR_COLOR
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color = Color.WHITE
	env.ambient_light_energy = 0.55
	cam.environment = env
	var sun := DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-45, 40, 0)
	sun.light_energy = 0.8
	view.add_child(sun)
	for i in 8:
		await process_frame
	view.get_texture().get_image().save_png(out + "/car.png")
	DirAccess.remove_absolute("user://art.json")
	quit()
