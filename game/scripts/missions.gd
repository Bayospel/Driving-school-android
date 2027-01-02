class_name Missions
## Positions are metres along the lap (about 3.4 km). "to" below "from" wraps past the start.
## steps = passengers and parcels, done in order. slow = a slow lorry to overtake.

const LIST := [
	{"title": "First drive", "goal": "Hold BRAKE, tap D and drive to the green gate.",
		"from": 20, "to": 260, "reward": 60},
	{"title": "Stop signs", "goal": "Come to a full stop at both STOP signs.",
		"from": 20, "to": 390, "reward": 80, "stops": [180, 330]},
	{"title": "Town drive", "goal": "Obey the light and the sign. Stay at 50 km/h or less.",
		"from": 20, "to": 520, "reward": 100, "limit": 50, "lights": [215], "stops": [360]},
	{"title": "Cone weave", "goal": "Weave round six cones without touching one.",
		"from": 1000, "to": 1280, "reward": 120, "cones": [1040, 1072, 1104, 1136, 1168, 1200]},
	{"title": "Parallel parking", "goal": "Reverse into the yellow bay, stop straight and select P.",
		"from": 142, "to": 160, "par": 60, "reward": 150, "park": 120},
	{"title": "Roundabout", "goal": "Stop at the sign, then go round the island keeping right, at 40 km/h.",
		"from": 330, "to": 720, "reward": 150, "stops": [440], "limit": 40},
	{"title": "First passenger", "goal": "Pick up your passenger, drive gently and drop her off.",
		"from": 20, "to": 660, "reward": 180, "steps": [["pick", 150], ["drop", 600]], "smooth": true},
	{"title": "Market day", "goal": "30 km/h in the market. Stop for people crossing.",
		"from": 660, "to": 980, "reward": 200, "limit": 30, "crossings": [730, 820, 900]},
	{"title": "School run", "goal": "Carry the pupil to school. Watch the crossings and the sign.",
		"from": 20, "to": 520, "reward": 220, "steps": [["pick", 80], ["drop", 470]],
		"crossings": [260, 400], "stops": [190], "smooth": true},
	{"title": "Expressway overtake", "goal": "A slow lorry is ahead. Overtake it safely and reach the gate.",
		"from": 970, "to": 1570, "reward": 220, "slow": [1060], "limit": 100},
	{"title": "Parcel over the bridge", "goal": "Collect the parcel, cross the river and deliver it in time.",
		"from": 1380, "to": 2040, "reward": 250, "steps": [["pick", 1450], ["drop", 1985]], "time_limit": 150},
	{"title": "Bad road", "goal": "Cross the broken road below 30 km/h.",
		"from": 1900, "to": 2130, "reward": 200, "rough_limit": 30},
	{"title": "Village and mud", "goal": "Take the farmer home through the village and the mud.",
		"from": 2110, "to": 2480, "reward": 250, "steps": [["pick", 2160], ["drop", 2440]],
		"crossings": [2230]},
	{"title": "Hill climb", "goal": "Over the hills: stop at both signs and do not roll back.",
		"from": 2440, "to": 2990, "reward": 260, "stops": [2645, 2830], "limit": 60},
	{"title": "Rainy day", "goal": "The road is slippery. Brake early, stop at the light and the crossing.",
		"from": 2960, "to": 340, "reward": 280, "lights": [215], "crossings": [100], "limit": 50, "rain": true},
	{"title": "Rush hour", "goal": "Heavy traffic, lights and roundabout. Arrive before time runs out.",
		"from": 20, "to": 980, "reward": 320, "traffic": 14, "lights": [215, 690],
		"crossings": [850], "time_limit": 260},
	{"title": "Night taxi", "goal": "Two passengers, in the dark, with traffic.",
		"from": 20, "to": 2050, "reward": 450, "night": true, "traffic": 8, "smooth": true,
		"steps": [["pick", 100], ["drop", 700], ["pick", 950], ["drop", 1950]], "lights": [215]},
	{"title": "Emergency run", "goal": "Rush medicine across the bridge. Overtake, but do not crash.",
		"from": 960, "to": 2400, "reward": 450, "slow": [1150], "traffic": 4,
		"steps": [["drop", 2340]], "time_limit": 220},
	{"title": "Truck in the rain", "goal": "Haul cargo through the rain with the heavy truck.",
		"from": 960, "to": 2080, "reward": 500, "steps": [["pick", 1000], ["drop", 2020]],
		"rain": true, "traffic": 5, "vehicle": "cargo"},
	{"title": "Full licence test", "goal": "The whole 3.4 km: signs, lights, crossings, a passenger and traffic.",
		"from": 20, "to": 3420, "reward": 900, "traffic": 9, "stops": [360, 2830], "lights": [215, 690],
		"crossings": [850, 3200], "steps": [["pick", 150], ["drop", 2200]]},
]

static func metres(m: Dictionary, road_length := 3440.0) -> float:
	return fposmod(float(m.to) - float(m.from), road_length)

## Seconds to beat for the third star.
static func par(m: Dictionary) -> int:
	if m.has("par"):
		return m.par
	var extra: int = m.get("stops", []).size() * 6 + m.get("lights", []).size() * 6 \
		+ m.get("crossings", []).size() * 7 + m.get("steps", []).size() * 7
	return int(metres(m) / (6.0 if m.get("vehicle", "") == "cargo" else 8.5 if m.get("rain", false) or m.has("cones") else 9.0)) + extra + 20
