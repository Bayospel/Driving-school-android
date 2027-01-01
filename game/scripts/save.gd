class_name Save
extends RefCounted
## Coins, vehicles and stars, kept on the phone.

var path := "user://save.json"
var coins := 0
var owned: Array = ["sedan"]
var vehicle := "sedan"
var stars := {}  # mission number (as text) -> 1 to 3
var bonus_day := ""

func load_file() -> void:
	if not FileAccess.file_exists(path):
		return
	var data = JSON.parse_string(FileAccess.get_file_as_string(path))
	if not data is Dictionary:
		return
	coins = int(data.get("coins", 0))
	owned = data.get("owned", ["sedan"])
	vehicle = data.get("vehicle", "sedan")
	stars = data.get("stars", {})
	bonus_day = data.get("bonus_day", "")

func store() -> void:
	var file := FileAccess.open(path, FileAccess.WRITE)
	if file:
		file.store_string(JSON.stringify({"coins": coins, "owned": owned, "vehicle": vehicle,
			"stars": stars, "bonus_day": bonus_day}))

func buy(id: String) -> bool:
	var price: int = Garage.spec(id).price
	if id in owned or coins < price:
		return false
	coins -= price
	owned.append(id)
	vehicle = id
	store()
	return true

func stars_for(level: int) -> int:
	return int(stars.get(str(level), 0))

func unlocked(level: int) -> bool:
	return level == 0 or stars_for(level - 1) > 0

## Full reward the first time and for each new star; a small one for replays.
func finish(level: int, earned: int, reward: int) -> int:
	var before := stars_for(level)
	var won := reward / 5
	if before == 0:
		won = reward + reward / 4 * (earned - 1)
	elif earned > before:
		won += reward / 4 * (earned - before)
	stars[str(level)] = maxi(earned, before)
	coins += won
	store()
	return won

## Once a day. Returns 0 if already taken.
func daily_bonus(today: String) -> int:
	if bonus_day == today:
		return 0
	bonus_day = today
	coins += 50
	store()
	return 50
