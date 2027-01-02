class_name Menus
extends Control
## Home, mission list, garage and result screens.

signal mission_chosen(level: int)
signal free_drive
signal resumed
signal quit_drive

const NAVY := Color("00265f")
const ORANGE := Color("ff552e")

var save: Save
var page := ""
var _sheet := -1  # which page of missions is open

func _ready() -> void:
	set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)

func _clear(title: String) -> VBoxContainer:
	for c in get_children():
		c.queue_free()
	visible = true
	var shade := ColorRect.new()
	shade.color = Color(0.02, 0.06, 0.14, 0.72)
	shade.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	add_child(shade)
	var margin := MarginContainer.new()
	margin.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	for side in ["left", "right", "top", "bottom"]:
		margin.add_theme_constant_override("margin_" + side, 36)
	add_child(margin)
	var column := VBoxContainer.new()
	column.add_theme_constant_override("separation", 18)
	margin.add_child(column)
	var head := HBoxContainer.new()
	head.add_child(_label(title, 40, true))
	head.add_child(_label("%d coins" % save.coins, 34))
	column.add_child(head)
	return column

func _label(text: String, px: int, stretch := false, color := Color.WHITE) -> Label:
	var l := Label.new()
	l.text = text
	l.add_theme_font_size_override("font_size", px)
	l.add_theme_color_override("font_color", color)
	if stretch:
		l.size_flags_horizontal = Control.SIZE_EXPAND_FILL
	return l

func _button(text: String, action: Callable, color := NAVY, min_size := Vector2(280, 90)) -> Button:
	var b := Button.new()
	b.text = text
	b.custom_minimum_size = min_size
	b.add_theme_font_size_override("font_size", 28)
	var box := StyleBoxFlat.new()
	box.bg_color = color
	box.set_corner_radius_all(16)
	for state in ["normal", "hover", "focus", "pressed"]:
		b.add_theme_stylebox_override(state, box)
	var off := box.duplicate()
	off.bg_color = Color(0.2, 0.22, 0.27, 0.9)
	b.add_theme_stylebox_override("disabled", off)
	b.pressed.connect(action)
	return b

func _row(column: VBoxContainer) -> HBoxContainer:
	var row := HBoxContainer.new()
	row.alignment = BoxContainer.ALIGNMENT_CENTER
	row.add_theme_constant_override("separation", 18)
	column.add_child(row)
	return row

func _space(column: VBoxContainer) -> void:
	var gap := Control.new()
	gap.size_flags_vertical = Control.SIZE_EXPAND_FILL
	column.add_child(gap)

func home(note := "") -> void:
	page = "home"
	var column := _clear("E&U Drive")
	_space(column)
	if note != "":
		var n := _label(note, 30, false, Color("ffc010"))
		n.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
		column.add_child(n)
	var row := _row(column)
	row.add_child(_button("Missions", missions, ORANGE, Vector2(340, 150)))
	row.add_child(_button("Free drive\nearn as you go", func(): free_drive.emit(), NAVY, Vector2(340, 150)))
	row.add_child(_button("Garage", garage, NAVY, Vector2(340, 150)))
	_space(column)
	_row(column).add_child(_button("Exit game", func(): get_tree().quit(), NAVY, Vector2(240, 70)))

func missions() -> void:
	page = "missions"
	const PER := 8
	var sheets := ceili(Missions.LIST.size() / float(PER))
	if _sheet < 0:
		# Open on the sheet holding the next mission to do.
		_sheet = 0
		for i in Missions.LIST.size():
			if save.unlocked(i):
				_sheet = i / PER
	var column := _clear("Missions   %d of %d" % [_sheet + 1, sheets])
	var grid := GridContainer.new()
	grid.columns = 4
	grid.add_theme_constant_override("h_separation", 14)
	grid.add_theme_constant_override("v_separation", 14)
	grid.size_flags_vertical = Control.SIZE_EXPAND_FILL
	column.add_child(grid)
	for i in range(_sheet * PER, mini((_sheet + 1) * PER, Missions.LIST.size())):
		var m: Dictionary = Missions.LIST[i]
		var got := save.stars_for(i)
		var status := "Locked"
		if save.unlocked(i):
			status = "Stars %d of 3" % got if got else "%d coins" % m.reward
		var b := _button("%d. %s\n%s" % [i + 1, m.title, status], func(): mission_chosen.emit(i),
			ORANGE if save.unlocked(i) and got == 0 else NAVY, Vector2(0, 180))
		b.disabled = not save.unlocked(i)
		b.size_flags_horizontal = Control.SIZE_EXPAND_FILL
		b.add_theme_font_size_override("font_size", 24)
		b.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
		grid.add_child(b)
	var row := _row(column)
	var back := _button("Previous", func(): _sheet -= 1; missions())
	back.disabled = _sheet == 0
	row.add_child(back)
	row.add_child(_button("Home", home))
	var next := _button("Next", func(): _sheet += 1; missions())
	next.disabled = _sheet >= sheets - 1
	row.add_child(next)

func garage() -> void:
	page = "garage"
	var column := _clear("Garage")
	_space(column)
	var row := _row(column)
	for id in Garage.ORDER:
		var spec := Garage.spec(id)
		var card := VBoxContainer.new()
		card.add_theme_constant_override("separation", 10)
		card.add_child(_label(spec.name, 25))
		card.add_child(_label(spec.note, 19, false, Color("b8c4dc")))
		card.add_child(_label("Top %d km/h" % int(spec.top * 3.6), 19, false, Color("b8c4dc")))
		var b: Button
		if save.vehicle == id:
			b = _button("Selected", func(): pass, ORANGE, Vector2(210, 90))
		elif id in save.owned:
			b = _button("Use", func(): save.vehicle = id; save.store(); garage(), NAVY, Vector2(210, 90))
		else:
			b = _button("Buy: %d" % spec.price, func(): save.buy(id); garage(), NAVY, Vector2(210, 90))
			b.disabled = save.coins < spec.price
		card.add_child(b)
		row.add_child(card)
	_space(column)
	_row(column).add_child(_button("Back", home))

func result(level: int, passed: bool, earned: int, won: int, reason: String) -> void:
	page = "result"
	var column := _clear("Mission %d" % (level + 1))
	_space(column)
	var lines := [["Passed!" if passed else "Failed", 56], [reason, 30]]
	if passed:
		lines.append(["Stars %d of 3    +%d coins" % [earned, won], 36])
		lines.append(["Stars: finish, no mistakes, beat %d seconds" % Missions.par(Missions.LIST[level]), 22])
	for line in lines:
		var l := _label(line[0], line[1])
		l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
		column.add_child(l)
	_space(column)
	var row := _row(column)
	row.add_child(_button("Missions", missions))
	row.add_child(_button("Retry", func(): mission_chosen.emit(level)))
	if passed and level + 1 < Missions.LIST.size():
		row.add_child(_button("Next", func(): mission_chosen.emit(level + 1), ORANGE))

func briefing(level: int, start: Callable) -> void:
	page = "briefing"
	var m: Dictionary = Missions.LIST[level]
	var column := _clear("Mission %d: %s" % [level + 1, m.title])
	_space(column)
	var length := 0.0 if m.has("park") else Missions.metres(m)
	var facts := _label("%s%d coins" % ["%.1f km   " % (length / 1000.0) if length else "", m.reward], 26, false, Color("ffc010"))
	facts.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	column.add_child(facts)
	var goal := _label(m.goal, 34)
	goal.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	goal.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	column.add_child(goal)
	_space(column)
	var row := _row(column)
	row.add_child(_button("Back", missions))
	row.add_child(_button("Start", start, ORANGE))

func pause() -> void:
	page = "pause"
	var column := _clear("Paused")
	_space(column)
	var row := _row(column)
	row.add_child(_button("Resume", func(): resumed.emit(), ORANGE))
	row.add_child(_button("Home", func(): quit_drive.emit()))
	_space(column)
