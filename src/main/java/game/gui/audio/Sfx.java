package game.gui.audio;

/** Every sound effect in the game, each rendered procedurally by {@link #render()}. */
public enum Sfx
{
	CLICK(0.30), PURCHASE(0.55), ERROR(0.28), SHELL(0.75), SPEAR(0.55), VOLLEY(0.70), TRAP(0.65), HIT(0.55),
	DEATH(0.60), WALL_HIT(0.70), BREACH(0.90), STEP(0.70), PHASE(0.75), GAME_OVER(0.70);

	final double peak;

	Sfx(double peak)
	{
		this.peak = peak;
	}

	float[] render()
	{
		Synth s = new Synth(ordinal() * 7919L + 17);
		float[] b;
		switch (this)
		{
		case CLICK:
			b = Synth.buffer(0.06);
			s.sine(b, 0, 0.05, 1900, 1500, 0.6, 0.001, 0.012);
			s.noise(b, 0, 0.02, 6000, 3000, 0.3, 0.0005, 0.004, true);
			break;
		case PURCHASE:
			// Ratchet of a mount being bolted down, then a brass chime.
			b = Synth.buffer(0.7);
			for (int i = 0; i < 4; i++)
			{
				s.noise(b, i * 0.035, 0.03, 5000, 2500, 0.5, 0.0005, 0.006, true);
			}
			s.sine(b, 0.15, 0.5, 880, 880, 0.35, 0.003, 0.18);
			s.sine(b, 0.15, 0.5, 2640, 2640, 0.08, 0.003, 0.06);
			s.sine(b, 0.24, 0.45, 1318.5, 1318.5, 0.3, 0.003, 0.2);
			Synth.reverb(b, 0.25, 0.6);
			break;
		case ERROR:
			b = Synth.buffer(0.32);
			Synth.square(b, 0, 0.12, 146, 0.3);
			Synth.square(b, 0.14, 0.16, 110, 0.3);
			break;
		case SHELL:
			// Cannon: pressure thump, blast noise, rolling tail.
			b = Synth.buffer(1.3);
			s.sine(b, 0, 0.7, 120, 38, 1.0, 0.002, 0.16);
			s.noise(b, 0, 0.9, 3500, 180, 0.9, 0.001, 0.13, false);
			s.noise(b, 0, 0.03, 8000, 8000, 0.4, 0.0005, 0.008, true);
			Synth.reverb(b, 0.35, 1.0);
			break;
		case SPEAR:
			// A heavy bolt released from a long-range launcher: crack, then whoosh.
			b = Synth.buffer(0.6);
			s.noise(b, 0, 0.02, 9000, 9000, 0.7, 0.0005, 0.006, true);
			s.sine(b, 0, 0.12, 320, 90, 0.5, 0.001, 0.04);
			s.noise(b, 0.01, 0.45, 900, 4200, 0.55, 0.12, 0.12, true);
			Synth.reverb(b, 0.2, 0.8);
			break;
		case VOLLEY:
			b = Synth.buffer(1.4);
			for (int i = 0; i < 3; i++)
			{
				double t = i * 0.09;
				s.sine(b, t, 0.5, 160 - i * 15, 50, 0.6, 0.002, 0.1);
				s.noise(b, t, 0.6, 3000, 220, 0.55, 0.001, 0.09, false);
			}
			Synth.reverb(b, 0.35, 1.0);
			break;
		case TRAP:
			// Iron spikes slamming up: inharmonic clang plus scrape.
			b = Synth.buffer(1.0);
			double[] partials = { 523, 1187, 1713, 2540, 3311 };
			for (int i = 0; i < partials.length; i++)
			{
				s.sine(b, 0, 0.9, partials[i], partials[i] * 0.995, 0.28 / (i + 1) + 0.05, 0.001, 0.25 - i * 0.03);
			}
			s.noise(b, 0, 0.15, 7000, 2000, 0.5, 0.0005, 0.03, true);
			s.sine(b, 0, 0.3, 90, 45, 0.5, 0.002, 0.08);
			Synth.reverb(b, 0.25, 0.7);
			break;
		case HIT:
			b = Synth.buffer(0.35);
			s.sine(b, 0, 0.3, 95, 48, 0.9, 0.001, 0.07);
			s.noise(b, 0, 0.12, 2200, 400, 0.6, 0.0005, 0.025, false);
			break;
		case DEATH:
			// A long, low groan that sinks, then the body hitting the ground.
			b = Synth.buffer(1.8);
			s.saw(b, 0, 0.75, 92, 0.55, 0.06, 0.25, 520, 0.035);
			s.saw(b, 0, 0.75, 61, 0.35, 0.06, 0.25, 380, 0.03);
			s.noise(b, 0, 0.9, 700, 250, 0.18, 0.05, 0.3, false);
			s.sine(b, 0.85, 0.7, 70, 32, 1.0, 0.003, 0.18);
			s.noise(b, 0.85, 0.7, 1600, 150, 0.6, 0.002, 0.12, false);
			s.crackle(b, 0.88, 0.5, 60, 0.2);
			Synth.reverb(b, 0.3, 1.0);
			break;
		case WALL_HIT:
			b = Synth.buffer(1.1);
			s.sine(b, 0, 0.5, 80, 40, 0.9, 0.002, 0.12);
			s.noise(b, 0, 0.6, 2500, 300, 0.7, 0.001, 0.09, false);
			s.crackle(b, 0.02, 0.7, 180, 0.35);
			Synth.reverb(b, 0.3, 0.9);
			break;
		case BREACH:
			b = Synth.buffer(3.2);
			s.sine(b, 0, 2.0, 60, 25, 1.0, 0.01, 0.6);
			s.noise(b, 0, 2.6, 900, 120, 1.0, 0.05, 0.7, false);
			s.crackle(b, 0.05, 2.2, 260, 0.45);
			s.noise(b, 0, 0.05, 8000, 8000, 0.5, 0.0005, 0.015, true);
			Synth.reverb(b, 0.45, 1.3);
			break;
		case STEP:
			b = Synth.buffer(0.6);
			s.sine(b, 0, 0.5, 58, 30, 1.0, 0.004, 0.13);
			s.noise(b, 0, 0.3, 400, 120, 0.4, 0.004, 0.08, false);
			break;
		case PHASE:
			// A war horn on the wall: two voices a fifth apart, then a drum hit.
			b = Synth.buffer(3.0);
			s.saw(b, 0, 1.5, Synth.midi(50), 0.6, 0.25, 0.7, 900, 0.012);
			s.saw(b, 0.1, 1.4, Synth.midi(57), 0.45, 0.3, 0.7, 1100, 0.012);
			s.drum(b, 0, 70, 0.7);
			Synth.reverb(b, 0.45, 1.3);
			break;
		case GAME_OVER:
			// Low minor chord that sinks a semitone and fades out.
			b = Synth.buffer(4.5);
			int[] chord = { 38, 50, 53, 57 };
			for (int note : chord)
			{
				s.saw(b, 0, 1.4, Synth.midi(note), 0.32, 0.4, 0.9, 700, 0.008);
				s.saw(b, 1.6, 1.6, Synth.midi(note - 1), 0.32, 0.3, 1.2, 520, 0.008);
			}
			s.drum(b, 0, 55, 0.9);
			s.drum(b, 1.6, 48, 0.9);
			Synth.reverb(b, 0.5, 1.4);
			break;
		default:
			b = Synth.buffer(0.01);
		}
		Synth.master(b, peak);
		Synth.fadeEdges(b, 0.002);
		return b;
	}
}
