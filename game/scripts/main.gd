extends Node3D

var road: Road
var car: Car
var course: Course
var camera := Camera3D.new()
var controls := Controls.new()
var sound: AudioStreamPlayer = preload("res://scripts/engine_sound.gd").new()
var save := Save.new()
var menus := Menus.new()
var sun: DirectionalLight3D
var env: Environment
var inside := false
var level := -1  # -1 is free drive
var free_metres := 0.0
var raining := false
var rain := CPUParticles3D.new()

func _ready() -> void:
	_sky()
	road = Road.new()
	add_child(road)
	camera.far = 520
	camera.fov = 68
	add_child(camera)
	add_child(sound)
	_build_rain()
	var layer := CanvasLayer.new()
	add_child(layer)
	layer.add_child(controls)
	controls.camera_pressed.connect(func(): inside = not inside; _place_camera(1.0))
	controls.reset_pressed.connect(reset)
	controls.menu_pressed.connect(pause)
	save.load_file()
	menus.save = save
	layer.add_child(menus)
	menus.mission_chosen.connect(brief)
	menus.free_drive.connect(func(): start(-1))
	menus.resumed.connect(resume)
	menus.quit_drive.connect(func(): get_tree().paused = false; show_menu())
	menus.process_mode = Node.PROCESS_MODE_ALWAYS
	var won := save.daily_bonus(Time.get_date_string_from_system())
	show_menu("Daily bonus: +%d coins" % won if won else "")

## The phone's back button steps back one screen, and only leaves from the home screen.
func _notification(what: int) -> void:
	if what != NOTIFICATION_WM_GO_BACK_REQUEST:
		return
	if car and not get_tree().paused and controls.visible:
		pause()
	elif menus.page == "pause":
		resume()
	elif menus.page == "home":
		get_tree().quit()
	else:
		get_tree().paused = false
		show_menu()

func _sky() -> void:
	var sky := ProceduralSkyMaterial.new()
	sky.sky_top_color = Color("3f7fd1")
	sky.sky_horizon_color = Color("cfe3f5")
	sky.ground_horizon_color = Color("cfe3f5")
	sky.ground_bottom_color = Color("6f8a44")
	env = Environment.new()
	env.background_mode = Environment.BG_SKY
	env.sky = Sky.new()
	env.sky.sky_material = sky
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.ambient_light_color = Color("c4d4ea")
	env.ambient_light_energy = 0.7
	env.fog_enabled = true
	env.fog_mode = Environment.FOG_MODE_DEPTH
	env.fog_light_color = Color("cfe3f5")
	env.fog_depth_begin = 120
	env.fog_depth_end = 480
	env.fog_sky_affect = 0.0
	var world := WorldEnvironment.new()
	world.environment = env
	add_child(world)
	sun = DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-48, -35, 0)
	sun.light_energy = 0.9
	sun.shadow_enabled = true
	sun.directional_shadow_max_distance = 80
	add_child(sun)

func _night(on: bool) -> void:
	sun.light_energy = 0.12 if on else 0.9
	env.background_energy_multiplier = 0.10 if on else 1.0
	env.ambient_light_energy = 0.30 if on else 0.65
	env.fog_light_color = Color("0b1024") if on else Color("cfe3f5")

func _build_rain() -> void:
	var drop := BoxMesh.new()
	drop.size = Vector3(0.015, 0.5, 0.015)
	var m := Road.material(Color(0.8, 0.86, 0.95, 0.5))
	m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
	drop.material = m
	rain.mesh = drop
	rain.amount = 500
	rain.lifetime = 0.7
	rain.emission_shape = CPUParticles3D.EMISSION_SHAPE_BOX
	rain.emission_box_extents = Vector3(16, 1, 16)
	rain.direction = Vector3.DOWN
	rain.spread = 2.0
	rain.gravity = Vector3.ZERO
	rain.initial_velocity_min = 18.0
	rain.initial_velocity_max = 22.0
	rain.emitting = false
	rain.visible = false
	add_child(rain)

func _rain(on: bool) -> void:
	raining = on
	rain.emitting = on
	rain.visible = on
	if on:
		env.background_energy_multiplier = 0.55
		env.fog_light_color = Color("8a93a3")
		env.fog_depth_begin = 30
		env.fog_depth_end = 260
		sun.light_energy = 0.4
	else:
		env.fog_depth_begin = 120
		env.fog_depth_end = 480

func _leave() -> void:
	_rain(false)
	sound.stop()
	controls.visible = false
	controls.release_all()
	if course:
		course.queue_free()
		course = null
	if car:
		car.queue_free()
		car = null

func _overview() -> void:
	_night(false)
	camera.position = Vector3(-18, 12, -52)
	camera.look_at(Vector3(4, 1, 6))

func show_menu(note := "") -> void:
	_leave()
	_overview()
	menus.home(note)

func brief(p_level: int) -> void:
	_leave()
	_overview()
	menus.briefing(p_level, func(): start(p_level))

func pause() -> void:
	controls.release_all()
	controls.visible = false
	menus.pause()
	get_tree().paused = true

func resume() -> void:
	get_tree().paused = false
	menus.visible = false
	controls.visible = true

func start(p_level: int) -> void:
	get_tree().paused = false
	_leave()
	level = p_level
	var mission: Dictionary = Missions.LIST[level] if level >= 0 else {}
	var id: String = mission.get("vehicle", save.vehicle)
	car = Car.new()
	car.setup(id)
	var from := road.index_at(mission.get("from", 20.0))
	car.transform = road.spawn(from, 0.8)
	add_child(car)
	if level >= 0:
		course = Course.new()
		add_child(course)
		course.setup(road, car, mission)
		course.ended.connect(_mission_ended)
	free_metres = 0.0
	_night(mission.get("night", false))
	_rain(mission.get("rain", false))
	menus.visible = false
	controls.visible = true
	controls.gear = "P"
	controls.note = "Hold BRAKE, then tap D"
	controls.info = ""
	inside = false
	if mission.get("night", false):
		var beam := SpotLight3D.new()
		beam.position = Vector3(0, 1.2, car.spec.body.z / 2 + 0.2)
		beam.rotation_degrees = Vector3(-7, 180, 0)
		beam.spot_range = 45.0
		beam.spot_angle = 38.0
		beam.light_energy = 6.0
		beam.light_color = Color("fff1d0")
		car.add_child(beam)
	sound.play()
	_place_camera(1.0)

func _mission_ended(passed: bool, stars: int, reason: String) -> void:
	var won := 0
	if passed:
		won = save.finish(level, stars, Missions.LIST[level].reward)
	var done := level
	# Deferred, because this is called from inside a physics step.
	(func(): _leave(); _overview(); menus.result(done, passed, stars, won, reason)).call_deferred()

## Puts the vehicle back on the road where it is. In a mission it counts as a mistake.
func reset() -> void:
	if not car:
		return
	var i := road.nearest(car.global_position)
	car.linear_velocity = Vector3.ZERO
	car.angular_velocity = Vector3.ZERO
	car.global_transform = road.spawn(i, 0.8)
	_place_camera(1.0)
	if course:
		course.fault("reset", "Reset", 1.0)

func _place_camera(weight: float) -> void:
	var t := car.global_transform
	car.set_inside(inside)
	if inside:
		var eye: Vector3 = car.spec.eye
		camera.global_position = t * eye
		camera.look_at(t * (eye + Vector3(-eye.x * 0.3, -0.25, 6.0)), t.basis.y)
		camera.near = 0.08
	else:
		var flat := Vector3(t.basis.z.x, 0, t.basis.z.z).normalized()
		var offset: Vector3 = car.spec.chase
		var want := t.origin + flat * offset.z + Vector3.UP * offset.y
		camera.global_position = camera.global_position.lerp(want, weight)
		camera.look_at(t.origin + flat * 4.0 + Vector3.UP * 1.0)
		camera.near = 0.2

func apply_surface() -> void:
	var i := road.nearest(car.global_position)
	var p := car.global_position
	var off := Vector2(road.samples[i].x - p.x, road.samples[i].z - p.z).length() > Road.HALF_WIDTH + 0.5
	var where := "grass" if off else road.surface(i)
	var table := {"asphalt": [1.0, 0.0], "rough": [0.85, 0.02], "mud": [0.45, 0.10], "grass": [0.6, 0.12]}
	car.surface_grip = table[where][0] * (0.72 if raining else 1.0)
	car.drag = table[where][1]

func _physics_process(delta: float) -> void:
	if not car:
		return
	car.throttle = controls.throttle
	car.brake_pedal = controls.brake
	car.steer_input = controls.steer
	car.gear = controls.gear
	controls.speed_kmh = car.forward_speed() * 3.6
	apply_surface()
	if car.global_position.y < -5 or car.global_transform.basis.y.y < 0.2:
		reset()
	sound.update(car.rpm, car.throttle, car.spec.mass > 3000)
	if course:
		var clock := "%d s left" % course.seconds_left() if course.mission.has("time_limit") else "%d s" % int(course.time)
		controls.info = "%s   %s   mistakes %d" % [course.objective(), clock, course.faults]
		if course.message != "":
			controls.note = course.message
		elif car.gear != "P":
			controls.note = ""
	else:
		# Free drive pays 1 coin for every 25 metres of road driven forwards.
		var i := road.nearest(car.global_position)
		var p := car.global_position
		if car.forward_speed() > 2.0 and Vector2(road.samples[i].x - p.x, road.samples[i].z - p.z).length() < Road.HALF_WIDTH:
			free_metres += car.forward_speed() * delta
			if free_metres >= 25.0:
				free_metres -= 25.0
				save.coins += 1
				save.store()
		controls.info = "Free drive   %d coins" % save.coins
		if car.gear != "P":
			controls.note = ""

func _process(delta: float) -> void:
	if car and not get_tree().paused:
		_place_camera(minf(1.0, delta * 6.0))
	if raining:
		rain.global_position = camera.global_position + Vector3.UP * 9.0
