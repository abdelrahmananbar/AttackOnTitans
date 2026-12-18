package game.gui.audio;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;

/**
 * Software mixer on a single output line. Sound effects overlap freely, music
 * loops and crossfades between tracks, and everything is synthesized at
 * start-up on a background thread. If no audio device is available the game
 * simply runs silently.
 */
public final class SoundEngine
{
	private static final AudioFormat FORMAT = new AudioFormat(Synth.RATE, 16, 1, true, false);
	private static final int BLOCK = 512;
	private static final int MAX_VOICES = 24;
	private static final float MUSIC_VOLUME = 0.85f;
	private static final float FADE_PER_SAMPLE = 1f / (Synth.RATE * 1.4f);

	private final Map<Sfx, float[]> effects = new EnumMap<>(Sfx.class);
	private final Map<Music.Track, float[]> tracks = new EnumMap<>(Music.Track.class);
	private final long[] lastPlayed = new long[Sfx.values().length];
	private final ConcurrentLinkedQueue<Voice> incoming = new ConcurrentLinkedQueue<>();

	private volatile boolean running = true;
	private volatile boolean muted;
	private volatile Music.Track wantedTrack;
	private volatile Thread mixerThread;

	private static final class Voice
	{
		final float[] data;
		final float gain;
		int pos;

		Voice(float[] data, float gain)
		{
			this.data = data;
			this.gain = gain;
		}
	}

	private static final class MusicVoice
	{
		final Music.Track track;
		final float[] data;
		int pos;
		float level;
		float target = 1f;

		MusicVoice(Music.Track track, float[] data)
		{
			this.track = track;
			this.data = data;
		}
	}

	/** Renders all sounds in the background and starts the mixer. Returns at once. */
	public void start()
	{
		Thread loader = new Thread(this::renderAll, "sound-render");
		loader.setDaemon(true);
		loader.start();

		Thread mixer = new Thread(this::mixLoop, "sound-mixer");
		mixer.setDaemon(true);
		mixerThread = mixer;
		mixer.start();
	}

	private void renderAll()
	{
		try
		{
			for (Sfx sfx : Sfx.values())
			{
				float[] data = sfx.render();
				synchronized (effects)
				{
					effects.put(sfx, data);
				}
			}
			for (Music.Track track : Music.Track.values())
			{
				float[] data = Music.render(track);
				synchronized (tracks)
				{
					tracks.put(track, data);
				}
			}
		}
		catch (Throwable t)
		{
			System.err.println("Sound synthesis failed, continuing without audio: " + t);
		}
	}

	public void play(Sfx sfx)
	{
		play(sfx, 1f);
	}

	/** Plays an effect. Repeats of the same effect within 45 ms are merged. */
	public void play(Sfx sfx, float gain)
	{
		if (muted)
		{
			return;
		}
		long now = System.nanoTime();
		if (now - lastPlayed[sfx.ordinal()] < 45_000_000L)
		{
			return;
		}
		float[] data;
		synchronized (effects)
		{
			data = effects.get(sfx);
		}
		if (data != null)
		{
			lastPlayed[sfx.ordinal()] = now;
			incoming.add(new Voice(data, gain));
		}
	}

	/** Crossfades to the given music track. It starts as soon as it has been rendered. */
	public void music(Music.Track track)
	{
		wantedTrack = track;
	}

	public boolean isMuted()
	{
		return muted;
	}

	public void setMuted(boolean muted)
	{
		this.muted = muted;
	}

	public void shutdown()
	{
		running = false;
		Thread t = mixerThread;
		if (t != null)
		{
			t.interrupt();
		}
	}

	private void mixLoop()
	{
		SourceDataLine line;
		try
		{
			line = AudioSystem.getSourceDataLine(FORMAT);
			line.open(FORMAT, BLOCK * 2 * 6);
			line.start();
		}
		catch (Exception | LinkageError e)
		{
			System.err.println("No audio output available, continuing without sound: " + e.getMessage());
			return;
		}

		List<Voice> voices = new ArrayList<>();
		List<MusicVoice> music = new ArrayList<>();
		float[] mix = new float[BLOCK];
		byte[] out = new byte[BLOCK * 2];
		float master = 1f;

		while (running)
		{
			Voice v;
			while ((v = incoming.poll()) != null)
			{
				voices.add(v);
				if (voices.size() > MAX_VOICES)
				{
					voices.remove(0);
				}
			}
			updateMusic(music);

			java.util.Arrays.fill(mix, 0f);
			for (Iterator<Voice> it = voices.iterator(); it.hasNext();)
			{
				Voice voice = it.next();
				int n = Math.min(BLOCK, voice.data.length - voice.pos);
				for (int i = 0; i < n; i++)
				{
					mix[i] += voice.data[voice.pos + i] * voice.gain;
				}
				voice.pos += n;
				if (voice.pos >= voice.data.length)
				{
					it.remove();
				}
			}
			for (Iterator<MusicVoice> it = music.iterator(); it.hasNext();)
			{
				MusicVoice m = it.next();
				for (int i = 0; i < BLOCK; i++)
				{
					if (m.level < m.target)
					{
						m.level = Math.min(m.target, m.level + FADE_PER_SAMPLE);
					}
					else if (m.level > m.target)
					{
						m.level = Math.max(m.target, m.level - FADE_PER_SAMPLE);
					}
					mix[i] += m.data[m.pos] * m.level * MUSIC_VOLUME;
					m.pos = (m.pos + 1) % m.data.length;
				}
				if (m.target == 0f && m.level == 0f)
				{
					it.remove();
				}
			}

			float targetMaster = muted ? 0f : 1f;
			for (int i = 0; i < BLOCK; i++)
			{
				master += (targetMaster - master) * 0.002f;
				float s = mix[i] * master;
				s = s > 1f ? 1f : (s < -1f ? -1f : s);
				int pcm = (int) (s * 32767);
				out[2 * i] = (byte) pcm;
				out[2 * i + 1] = (byte) (pcm >> 8);
			}
			line.write(out, 0, out.length);
		}
		line.stop();
		line.close();
	}

	private void updateMusic(List<MusicVoice> music)
	{
		Music.Track want = wantedTrack;
		MusicVoice active = null;
		for (MusicVoice m : music)
		{
			if (m.track == want && m.target > 0)
			{
				active = m;
			}
		}
		if (active != null || want == null)
		{
			for (MusicVoice m : music)
			{
				if (m != active)
				{
					m.target = 0f;
				}
			}
			return;
		}
		float[] data;
		synchronized (tracks)
		{
			data = tracks.get(want);
		}
		if (data == null)
		{
			return;
		}
		for (MusicVoice m : music)
		{
			m.target = 0f;
		}
		MusicVoice fresh = new MusicVoice(want, data);
		for (MusicVoice m : music)
		{
			// Returning to a track that is still fading out: pick it back up.
			if (m.track == want)
			{
				fresh = m;
			}
		}
		fresh.target = 1f;
		if (!music.contains(fresh))
		{
			music.add(fresh);
		}
	}
}
