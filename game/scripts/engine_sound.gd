extends AudioStreamPlayer
## A looping engine note made in code; pitch follows the revs.

func _ready() -> void:
	const RATE := 22050
	const HZ := 55
	var count := RATE  # one second holds a whole number of cycles, so it loops cleanly
	var data := PackedByteArray()
	data.resize(count * 2)
	var rng := RandomNumberGenerator.new()
	rng.seed = 3
	var noise := 0.0
	for i in count:
		var phase := TAU * HZ * i / RATE
		noise = lerpf(noise, rng.randf_range(-1, 1), 0.12)
		var v := 0.45 * sin(phase) + 0.25 * sin(phase * 2 + 0.6) + 0.14 * sin(phase * 3) + 0.08 * sin(phase * 0.5) + 0.12 * noise
		data.encode_s16(i * 2, int(clampf(v, -1, 1) * 16000))
	var wav := AudioStreamWAV.new()
	wav.format = AudioStreamWAV.FORMAT_16_BITS
	wav.mix_rate = RATE
	wav.data = data
	wav.loop_mode = AudioStreamWAV.LOOP_FORWARD
	wav.loop_end = count
	stream = wav

func update(rpm: float, throttle: float, heavy: bool) -> void:
	pitch_scale = clampf(rpm / (1900.0 if heavy else 1300.0), 0.35, 3.2)
	volume_db = -16.0 + throttle * 9.0
