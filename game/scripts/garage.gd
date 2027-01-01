class_name Garage
## Vehicles that can be bought with coins.

const ORDER := ["sedan", "farm", "offroad", "sport", "cargo"]

const BASE := {
	"model": "", "mass": 1200.0, "power": 2800.0, "brake": 26.0, "top": 38.0, "steer": 0.60,
	"radius": 0.405, "track": 0.74, "axles": [1.16, -0.89], "drive": [0], "stiffness": 38.0,
	"grip": 1.0, "body": Vector3(2.0, 0.6, 3.7), "eye": Vector3(0.38, 1.30, -0.10),
	"chase": Vector3(0, 2.8, -7.2),
}

static func spec(id: String) -> Dictionary:
	var extra: Dictionary = {
		"sedan": {"name": "City runabout", "price": 0, "model": "purple", "note": "Easy to drive"},
		"farm": {"name": "Farm pickup", "price": 300, "model": "red", "note": "Heavier, steady on bumps",
			"mass": 1600.0, "power": 3400.0, "brake": 34.0, "top": 34.0, "drive": [1], "grip": 1.1},
		"offroad": {"name": "Off-road 4x4", "price": 700, "model": "green", "note": "Grips in mud",
			"mass": 1700.0, "power": 3000.0, "brake": 38.0, "top": 36.0, "drive": [0, 1], "grip": 1.5},
		"sport": {"name": "Sport pickup", "price": 1500, "model": "yellow", "note": "Fast, needs care",
			"mass": 1350.0, "power": 4200.0, "brake": 34.0, "top": 50.0},
		"cargo": {"name": "Cargo truck", "price": 1000, "note": "Heavy, long to stop", "mass": 6000.0,
			"power": 4300.0, "brake": 55.0, "top": 25.0, "steer": 0.55, "radius": 0.52, "track": 1.08,
			"axles": [2.6, -1.3, -2.6], "drive": [1, 2], "stiffness": 48.0, "body": Vector3(2.4, 0.5, 7.2),
			"eye": Vector3(0.55, 2.25, 2.55), "chase": Vector3(0, 5.0, -13.0)},
	}[id]
	var out := BASE.duplicate()
	out.merge(extra, true)
	out["id"] = id
	return out
