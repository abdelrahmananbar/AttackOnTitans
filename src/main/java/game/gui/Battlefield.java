package game.gui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.IntConsumer;

import game.engine.Battle;
import game.engine.BattlePhase;
import game.engine.lanes.Lane;
import game.engine.titans.Titan;
import game.engine.weapons.VolleySpreadCannon;
import game.engine.weapons.Weapon;
import game.gui.audio.SoundEngine;
import game.gui.audio.Sfx;
import javafx.animation.AnimationTimer;
import javafx.geometry.VPos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.image.Image;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.ImagePattern;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.RadialGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.TextAlignment;

/**
 * The battlefield: one canvas showing every lane side-on, with the wall on the
 * left and titans walking in from the right. Turns are replayed from a
 * {@link TurnReport} as a short animation of movement, gunfire, kills and wall
 * damage, with matching sound.
 */
final class Battlefield extends Pane
{
	static final double PANEL = 214;

	private static final double SPAWN_DISTANCE = 90;
	private static final double MOVE_END = 0.55;

	private final Canvas backCanvas = new Canvas();
	private final Canvas canvas = new Canvas();
	private String backKey = "";
	private final Assets assets = Assets.get();
	private final Battle battle;
	private final SoundEngine sound;
	private final int laneCount;
	private final List<Map<Titan, VisualTitan>> visuals = new ArrayList<>();
	private final List<Particle> particles = new ArrayList<>();
	private final List<Projectile> projectiles = new ArrayList<>();
	private final List<Spike> spikes = new ArrayList<>();
	private final List<Floater> floaters = new ArrayList<>();
	private final double[] wallShake;
	private final double[] wallFlash;
	private final double[] fallenFor;
	private final double[] builtFlash;
	private final Random random = new Random(11);
	private final AnimationTimer timer;

	private int selected;
	private int hover = -1;
	private double shake;
	private double time;
	private long lastNanos;
	private Playback playback;
	private int[] firedSounds = new int[4];

	private static final class VisualTitan
	{
		final Titan titan;
		final int kind;
		final double seed;
		final int maxHealth;
		double distance;
		double from;
		double to;
		double moveStart;
		double moveEnd = -1;
		double walk;
		double stride;
		double attackStart = -1;
		double flash;
		double alpha = 1;
		double fadeIn = 1;
		double fall = -1;
		boolean fading;
		int health;

		VisualTitan(Titan titan, double seed)
		{
			this.titan = titan;
			this.kind = Assets.kindOf(titan);
			this.seed = seed;
			this.maxHealth = titan.getBaseHealth();
			this.distance = titan.getDistance();
			this.from = distance;
			this.to = distance;
			this.health = titan.getCurrentHealth();
			this.walk = seed * 10;
		}
	}

	private enum Kind
	{
		DUST, SPARK, DEBRIS, SMOKE, ASH, EMBER
	}

	private static final class Particle
	{
		Kind kind;
		double x, y, vx, vy, age, life, size, rot, vr;
		Color color;
	}

	private static final class Projectile
	{
		int type;
		double sx, sy, tx, ty, start, duration, arc;
	}

	private static final class Spike
	{
		double x, ground, start, height;
	}

	private static final class Floater
	{
		String text;
		double x, y, start, life;
		Color color;
		double size;
	}

	private static final class Event
	{
		final double at;
		final Runnable action;

		Event(double at, Runnable action)
		{
			this.at = at;
			this.action = action;
		}
	}

	private static final class Playback
	{
		final List<Event> events = new ArrayList<>();
		final Runnable done;
		double clock;
		double end;

		Playback(Runnable done)
		{
			this.done = done;
		}
	}

	Battlefield(Battle battle, SoundEngine sound, IntConsumer onLaneChosen)
	{
		this.battle = battle;
		this.sound = sound;
		this.laneCount = battle.getOriginalLanes().size();
		this.wallShake = new double[laneCount];
		this.wallFlash = new double[laneCount];
		this.builtFlash = new double[laneCount];
		this.fallenFor = new double[laneCount];
		java.util.Arrays.fill(fallenFor, -1);
		for (int i = 0; i < laneCount; i++)
		{
			visuals.add(new IdentityHashMap<>());
		}

		setMinSize(0, 0);
		for (Canvas c : new Canvas[] { backCanvas, canvas })
		{
			c.setManaged(false);
			c.widthProperty().bind(widthProperty());
			c.heightProperty().bind(heightProperty());
			getChildren().add(c);
		}

		canvas.setOnMouseMoved(e -> hover = e.getX() < getWidth() ? laneAt(e.getY()) : -1);
		canvas.setOnMouseExited(e -> hover = -1);
		canvas.setOnMouseClicked(e -> {
			int lane = laneAt(e.getY());
			if (lane >= 0)
			{
				onLaneChosen.accept(lane);
			}
		});

		reconcile();

		timer = new AnimationTimer()
		{
			@Override
			public void handle(long now)
			{
				double dt = lastNanos == 0 ? 0.016 : Math.min(0.05, (now - lastNanos) / 1e9);
				lastNanos = now;
				tick(dt);
				render();
			}
		};
		timer.start();
	}

	void stop()
	{
		timer.stop();
	}

	void setSelected(int lane)
	{
		selected = lane;
	}

	boolean isAnimating()
	{
		return playback != null;
	}

	/** Renders a single frame immediately; used for screenshots and tests. */
	void renderNow(double advanceSeconds)
	{
		double step = 1 / 60.0;
		for (double t = 0; t < advanceSeconds; t += step)
		{
			tick(step);
		}
		render();
	}

	private int laneAt(double y)
	{
		double laneH = getHeight() / laneCount;
		int lane = (int) (y / laneH);
		return lane >= 0 && lane < laneCount ? lane : -1;
	}

	// ------------------------------------------------------------------
	// Turn playback
	// ------------------------------------------------------------------

	void play(TurnReport report, Runnable done)
	{
		Playback p = new Playback(done);
		firedSounds = new int[4];
		boolean anything = false;

		for (int lane = 0; lane < laneCount; lane++)
		{
			final int li = lane;
			TurnReport.LaneReport r = report.lanes.get(lane);
			Map<Titan, VisualTitan> map = visuals.get(lane);

			if (r.purchasedType >= 0)
			{
				final int type = r.purchasedType;
				p.events.add(new Event(0.0, () -> weaponBuilt(li, type)));
				anything = true;
			}
			if (report.before.lost[lane])
			{
				continue;
			}

			for (Map.Entry<Titan, Integer> e : r.movedTo.entrySet())
			{
				VisualTitan v = map.get(e.getKey());
				if (v != null && v.fall < 0)
				{
					v.from = v.distance;
					v.to = e.getValue();
					v.moveStart = 0;
					v.moveEnd = MOVE_END;
					anything |= v.to != v.from;
				}
			}

			int fired = 0;
			for (TurnReport.Hit hit : r.hits)
			{
				VisualTitan v = map.get(hit.titan);
				if (v == null)
				{
					continue;
				}
				anything = true;
				double fireAt = 0.58 + Math.min(fired, 12) * 0.045;
				double impactAt = fireAt;
				boolean animate = fired < 16;
				if (animate)
				{
					for (int k = 0; k < hit.weaponTypes.size(); k++)
					{
						final int type = hit.weaponTypes.get(k);
						double at = fireAt + k * 0.07;
						p.events.add(new Event(at, () -> fire(li, v, type, hit.distance)));
						impactAt = Math.max(impactAt, at + flightTime(type));
					}
				}
				p.events.add(new Event(impactAt, () -> impact(li, v, hit, animate)));
				fired++;
			}

			if (r.wallDamage > 0)
			{
				anything = true;
				for (Titan t : r.attackers)
				{
					VisualTitan v = map.get(t);
					if (v != null)
					{
						p.events.add(new Event(1.0, () -> v.attackStart = time));
					}
				}
				final int damage = r.wallDamage;
				p.events.add(new Event(1.22, () -> wallHit(li, damage)));
			}
			if (r.fell)
			{
				p.events.add(new Event(1.4, () -> breach(li)));
			}

			if (!r.spawned.isEmpty() && !report.after.lost[lane])
			{
				anything = true;
				for (Titan t : r.spawned)
				{
					p.events.add(new Event(1.25, () -> spawn(li, t)));
				}
				boolean colossal = r.spawned.stream().anyMatch(t -> Assets.kindOf(t) == Assets.COLOSSAL);
				p.events.add(new Event(1.3, () -> sound.play(Sfx.STEP, colossal ? 1f : 0.55f)));
			}
		}

		double last = 0;
		for (Event e : p.events)
		{
			last = Math.max(last, e.at);
		}
		p.end = anything ? Math.max(0.95, last + 0.55) : 0.3;
		if (report.lanes.stream().anyMatch(r -> !r.spawned.isEmpty()))
		{
			p.end = Math.max(p.end, 1.9);
		}
		p.events.sort((a, b) -> Double.compare(a.at, b.at));
		playback = p;
	}

	private static double flightTime(int type)
	{
		switch (type)
		{
		case TurnReport.SPEAR:
			return 0.14;
		case TurnReport.VOLLEY:
			return 0.42;
		case TurnReport.TRAP:
			return 0.12;
		default:
			return 0.26;
		}
	}

	private void advancePlayback(double dt)
	{
		Playback p = playback;
		if (p == null)
		{
			return;
		}
		p.clock += dt;
		Iterator<Event> it = p.events.iterator();
		while (it.hasNext())
		{
			Event e = it.next();
			if (e.at > p.clock)
			{
				break;
			}
			e.action.run();
			it.remove();
		}
		if (p.clock >= p.end && p.events.isEmpty())
		{
			playback = null;
			reconcile();
			p.done.run();
		}
	}

	private void weaponBuilt(int lane, int type)
	{
		builtFlash[lane] = 1;
		double x = wallRight();
		double y = barrelY(lane, type);
		burst(Kind.SPARK, x + 6, y, 14, 140, Theme.BRASS);
		floater(Theme.WEAPON_NAMES[type] + " added", x + 18, y - 8, Theme.BRASS, 14, 1.4);
		sound.play(Sfx.PURCHASE);
	}

	private void fire(int lane, VisualTitan v, int type, int distance)
	{
		double sx = muzzleX();
		double sy = barrelY(lane, type) - weaponSize() * 0.12;
		double h = titanHeight(lane, v.kind);
		double tx = titanX(v.kind, distance, h);
		double ty = groundY(lane) - h * 0.62;

		if (type == TurnReport.TRAP)
		{
			Spike s = new Spike();
			s.x = tx;
			s.ground = groundY(lane);
			s.start = time;
			s.height = Math.max(18, h * 0.35);
			spikes.add(s);
		}
		else
		{
			int count = type == TurnReport.VOLLEY ? 3 : 1;
			for (int i = 0; i < count; i++)
			{
				Projectile pr = new Projectile();
				pr.type = type;
				pr.sx = sx;
				pr.sy = sy;
				pr.tx = tx + (i - 1) * 9;
				pr.ty = ty + (i - 1) * 6;
				pr.start = time + i * 0.05;
				pr.duration = flightTime(type);
				pr.arc = type == TurnReport.VOLLEY ? 60 + Math.abs(tx - sx) * 0.12 : (type == TurnReport.SHELL ? 14 : 0);
				projectiles.add(pr);
			}
			burst(Kind.SMOKE, sx + 6, sy, 3, 18, Color.web("#9A958A"));
			burst(Kind.SPARK, sx + 4, sy, 5, 110, Theme.EMBER);
		}

		if (firedSounds[type] < 2)
		{
			firedSounds[type]++;
			Sfx sfx = type == TurnReport.SPEAR ? Sfx.SPEAR
					: type == TurnReport.VOLLEY ? Sfx.VOLLEY : type == TurnReport.TRAP ? Sfx.TRAP : Sfx.SHELL;
			sound.play(sfx, firedSounds[type] == 1 ? 1f : 0.6f);
		}
	}

	private void impact(int lane, VisualTitan v, TurnReport.Hit hit, boolean animate)
	{
		double h = titanHeight(lane, v.kind);
		double x = titanX(v.kind, hit.distance, h);
		double y = groundY(lane) - h * 0.62;
		v.flash = 1;
		v.health = Math.max(0, v.health - hit.damage);
		if (animate)
		{
			burst(Kind.SPARK, x, y, 8, 160, Theme.PARCHMENT);
			floater("-" + hit.damage, x + 6, groundY(lane) - h - 18, Theme.PARCHMENT, 14, 0.9);
			sound.play(Sfx.HIT, 0.7f);
		}
		if (hit.killed)
		{
			v.fall = 0;
			v.health = 0;
			burst(Kind.DUST, x, groundY(lane), 14, 70, Color.web("#7A6B58"));
			floater("+" + hit.titan.getResourcesValue(), x - 10, groundY(lane) - h - 36, Theme.BRASS, 16, 1.2);
			sound.play(Sfx.DEATH, v.kind == Assets.COLOSSAL ? 1f : 0.75f);
		}
	}

	private void wallHit(int lane, int damage)
	{
		wallShake[lane] = 1;
		wallFlash[lane] = 1;
		shake = Math.max(shake, 4 + Math.min(8, damage / 40.0));
		double x = wallRight();
		double top = wallTop(lane);
		double bottom = groundY(lane);
		for (int i = 0; i < 10; i++)
		{
			Particle p = particle(Kind.DEBRIS, x + 2, top + random.nextDouble() * (bottom - top));
			p.vx = 40 + random.nextDouble() * 120;
			p.vy = -60 - random.nextDouble() * 120;
			p.size = 3 + random.nextDouble() * 4;
			p.color = Theme.STONE.interpolate(Theme.STONE_DARK, random.nextDouble());
		}
		burst(Kind.DUST, x + 10, bottom - 6, 8, 50, Color.web("#7A6B58"));
		floater("-" + damage, x - 4, top - 4, Theme.RUST.interpolate(Theme.PARCHMENT, 0.25), 16, 1.1);
		sound.play(Sfx.WALL_HIT);
	}

	private void breach(int lane)
	{
		fallenFor[lane] = 0;
		shake = 16;
		double ww = wallRight() - wallLeft();
		double x = wallLeft() + ww / 2;
		double top = wallTop(lane);
		double bottom = groundY(lane);
		for (int i = 0; i < 46; i++)
		{
			Particle p = particle(Kind.DEBRIS, x + (random.nextDouble() - 0.5) * ww,
					top + random.nextDouble() * (bottom - top));
			p.vx = (random.nextDouble() - 0.3) * 260;
			p.vy = -80 - random.nextDouble() * 260;
			p.size = 3 + random.nextDouble() * 7;
			p.color = Theme.STONE.interpolate(Theme.STONE_DARK, random.nextDouble());
		}
		burst(Kind.DUST, x, bottom - 10, 30, 120, Color.web("#8A7B68"));
		for (VisualTitan v : visuals.get(lane).values())
		{
			v.fading = true;
		}
		floater("Wall " + (lane + 1) + " has fallen", wallRight() + 30, (top + bottom) / 2, Theme.RUST
				.interpolate(Theme.PARCHMENT, 0.35), 22, 2.2);
		sound.play(Sfx.BREACH);
	}

	private void spawn(int lane, Titan t)
	{
		// New titans walk in from beyond the edge of the field over half a second.
		VisualTitan v = new VisualTitan(t, random.nextDouble());
		v.distance = SPAWN_DISTANCE + 14;
		v.from = v.distance;
		v.to = t.getDistance();
		v.fadeIn = 0;
		v.moveStart = playbackClock();
		v.moveEnd = v.moveStart + 0.55;
		visuals.get(lane).put(t, v);
	}

	private double playbackClock()
	{
		return playback == null ? 0 : playback.clock;
	}

	/** Matches the visual titans to the engine's state after a turn. */
	private void reconcile()
	{
		for (int lane = 0; lane < laneCount; lane++)
		{
			Lane l = battle.getOriginalLanes().get(lane);
			Map<Titan, VisualTitan> map = visuals.get(lane);
			if (l.isLaneLost())
			{
				if (fallenFor[lane] < 0)
				{
					fallenFor[lane] = 10;
				}
				for (VisualTitan v : map.values())
				{
					v.fading = true;
				}
				continue;
			}
			Collection<Titan> live = l.getTitans();
			Map<Titan, Boolean> present = new IdentityHashMap<>();
			for (Titan t : live)
			{
				present.put(t, true);
				VisualTitan v = map.get(t);
				if (v == null)
				{
					v = new VisualTitan(t, random.nextDouble());
					map.put(t, v);
				}
				v.distance = v.from = v.to = t.getDistance();
				v.moveEnd = -1;
				v.health = t.getCurrentHealth();
				v.fadeIn = 1;
			}
			map.values().removeIf(v -> !present.containsKey(v.titan) && v.fall < 0);
		}
	}

	// ------------------------------------------------------------------
	// Simulation
	// ------------------------------------------------------------------

	private void tick(double dt)
	{
		time += dt;
		advancePlayback(dt);
		double clock = playbackClock();

		for (int lane = 0; lane < laneCount; lane++)
		{
			wallShake[lane] = Math.max(0, wallShake[lane] - dt * 2.5);
			wallFlash[lane] = Math.max(0, wallFlash[lane] - dt * 2.2);
			builtFlash[lane] = Math.max(0, builtFlash[lane] - dt * 1.2);
			if (fallenFor[lane] >= 0)
			{
				fallenFor[lane] += dt;
			}

			for (Iterator<VisualTitan> it = visuals.get(lane).values().iterator(); it.hasNext();)
			{
				VisualTitan v = it.next();
				boolean moving = false;
				if (v.moveEnd > v.moveStart && playback != null)
				{
					double p = (clock - v.moveStart) / (v.moveEnd - v.moveStart);
					if (p >= 0)
					{
						v.distance = lerp(v.from, v.to, ease(p));
						moving = p < 1 && v.from != v.to;
					}
				}
				double target = moving ? 1 : 0;
				v.stride += (target - v.stride) * Math.min(1, dt * 8);
				double cadence = v.kind == Assets.ABNORMAL ? 13 : v.kind == Assets.COLOSSAL ? 5 : 8;
				v.walk += dt * (cadence * v.stride + 0.9);
				v.flash = Math.max(0, v.flash - dt * 4);
				v.fadeIn = Math.min(1, v.fadeIn + dt * 2.5);
				if (v.fall >= 0)
				{
					v.fall += dt / 0.75;
					if (v.fall > 1)
					{
						v.alpha -= dt * 1.6;
					}
				}
				if (v.fading)
				{
					v.alpha -= dt * 1.8;
				}
				if (v.alpha <= 0)
				{
					it.remove();
					continue;
				}
				if (v.kind == Assets.COLOSSAL && v.fall < 0 && random.nextDouble() < dt * 4)
				{
					double h = titanHeight(lane, v.kind);
					Particle p = particle(Kind.SMOKE, titanX(v.kind, v.distance, h) + (random.nextDouble() - 0.5) * h
							* 0.25, groundY(lane) - h * (0.55 + random.nextDouble() * 0.3));
					p.vy = -18 - random.nextDouble() * 14;
					p.vx = 6;
					p.size = h * 0.05;
					p.life = 1.6;
					p.color = Color.web("#C9C0B0");
				}
			}
		}

		shake = Math.max(0, shake - dt * 30);
		ambient(dt);

		for (Iterator<Particle> it = particles.iterator(); it.hasNext();)
		{
			Particle p = it.next();
			p.age += dt;
			if (p.age >= p.life)
			{
				it.remove();
				continue;
			}
			p.x += p.vx * dt;
			p.y += p.vy * dt;
			p.rot += p.vr * dt;
			switch (p.kind)
			{
			case DEBRIS:
				p.vy += 600 * dt;
				break;
			case SPARK:
				p.vy += 200 * dt;
				p.vx *= 1 - dt * 3;
				break;
			case DUST:
			case SMOKE:
				p.vx *= 1 - dt * 2;
				p.vy *= 1 - dt * 1.5;
				break;
			default:
				break;
			}
		}
		projectiles.removeIf(p -> time > p.start + p.duration);
		spikes.removeIf(s -> time > s.start + 0.7);
		floaters.removeIf(f -> time > f.start + f.life);
	}

	private void ambient(double dt)
	{
		BattlePhase phase = battle.getBattlePhase();
		double w = getWidth();
		double h = getHeight();
		if (w <= 0)
		{
			return;
		}
		double ashRate = 5 + (phase == BattlePhase.GRUMBLING ? 8 : 0);
		if (random.nextDouble() < dt * ashRate)
		{
			Particle p = particle(Kind.ASH, wallRight() + random.nextDouble() * (w - PANEL), random.nextDouble() * h);
			p.vx = -10 - random.nextDouble() * 12;
			p.vy = -4 + random.nextDouble() * 8;
			p.life = 4 + random.nextDouble() * 3;
			p.size = 1 + random.nextDouble() * 1.5;
			p.color = Color.web("#BDB4A3");
		}
		if (phase != BattlePhase.EARLY && random.nextDouble() < dt * (phase == BattlePhase.GRUMBLING ? 10 : 3))
		{
			Particle p = particle(Kind.EMBER, wallRight() + random.nextDouble() * (w - PANEL), h + 4);
			p.vx = -8 + random.nextDouble() * 10;
			p.vy = -30 - random.nextDouble() * 30;
			p.life = 3 + random.nextDouble() * 3;
			p.size = 1.2 + random.nextDouble() * 1.6;
			p.color = Theme.EMBER;
		}
	}

	private Particle particle(Kind kind, double x, double y)
	{
		Particle p = new Particle();
		p.kind = kind;
		p.x = x;
		p.y = y;
		p.life = 0.8;
		p.size = 3;
		p.color = Theme.PARCHMENT;
		particles.add(p);
		return p;
	}

	private void burst(Kind kind, double x, double y, int count, double speed, Color color)
	{
		for (int i = 0; i < count; i++)
		{
			Particle p = particle(kind, x, y);
			double a = random.nextDouble() * Math.PI * 2;
			double s = speed * (0.3 + random.nextDouble() * 0.7);
			p.vx = Math.cos(a) * s;
			p.vy = Math.sin(a) * s - (kind == Kind.DUST ? speed * 0.4 : 0);
			p.color = color;
			switch (kind)
			{
			case DUST:
				p.size = 6 + random.nextDouble() * 10;
				p.life = 0.9 + random.nextDouble() * 0.6;
				break;
			case SMOKE:
				p.size = 5 + random.nextDouble() * 5;
				p.life = 0.9;
				p.vx = Math.abs(p.vx) * 0.6 + 10;
				break;
			case SPARK:
				p.size = 1.5 + random.nextDouble() * 1.5;
				p.life = 0.25 + random.nextDouble() * 0.25;
				break;
			default:
				break;
			}
		}
	}

	private void floater(String text, double x, double y, Color color, double size, double life)
	{
		Floater f = new Floater();
		f.text = text;
		f.x = x;
		f.y = y;
		f.color = color;
		f.size = size;
		f.life = life;
		f.start = time;
		floaters.add(f);
	}

	// ------------------------------------------------------------------
	// Geometry
	// ------------------------------------------------------------------

	private double laneHeight()
	{
		return getHeight() / laneCount;
	}

	private double laneTop(int lane)
	{
		return lane * laneHeight();
	}

	private double groundY(int lane)
	{
		return laneTop(lane) + laneHeight() * 0.86;
	}

	private double wallTop(int lane)
	{
		return laneTop(lane) + laneHeight() * 0.1;
	}

	/** Pixels per sprite pixel for the wall, fixed by the intact wall so damage states line up. */
	private double wallScale()
	{
		Assets.WallSprite w = assets.walls[0];
		return (groundY(0) - wallTop(0)) / (w.ground - w.top);
	}

	private double wallLeft()
	{
		return PANEL + 2;
	}

	/** Where the wall's outer face meets the ground: titans stop here. */
	private double wallRight()
	{
		Assets.WallSprite w = assets.walls[0];
		return wallLeft() + (w.right - w.left) * wallScale();
	}

	private double weaponSize()
	{
		return Math.max(30, Math.min(72, laneHeight() * 0.32));
	}

	private double barrelY(int lane, int type)
	{
		double top = wallTop(lane);
		double h = groundY(lane) - top;
		return top + h * (0.2 + type * 0.2);
	}

	private double muzzleX()
	{
		return wallRight() + weaponSize() * 0.38;
	}

	private double titanHeight(int lane, int kind)
	{
		return laneHeight() * Assets.heightFactor(kind);
	}

	private double titanX(int kind, double distance, double h)
	{
		double start = wallRight() + 4 + h * 0.16;
		double usable = getWidth() - wallRight() - 70;
		return start + distance / SPAWN_DISTANCE * usable;
	}

	private double distanceX(double distance)
	{
		double start = wallRight() + 4;
		double usable = getWidth() - wallRight() - 70;
		return start + distance / SPAWN_DISTANCE * usable;
	}

	// ------------------------------------------------------------------
	// Rendering
	// ------------------------------------------------------------------

	private void render()
	{
		double w = getWidth();
		double h = getHeight();
		if (w <= 0 || h <= 0)
		{
			return;
		}
		// The backgrounds, range marks and side panels only change when the game state does,
		// so they live on their own canvas and are redrawn only then.
		String key = staticKey(w, h);
		if (!key.equals(backKey))
		{
			backKey = key;
			drawStatic(backCanvas.getGraphicsContext2D(), w, h);
		}

		GraphicsContext g = canvas.getGraphicsContext2D();
		g.clearRect(0, 0, w, h);
		g.save();
		if (shake > 0)
		{
			g.translate((random.nextDouble() - 0.5) * shake, (random.nextDouble() - 0.5) * shake);
		}
		for (int lane = 0; lane < laneCount; lane++)
		{
			// No clipping here: JavaFX canvas clips go through a mask texture and cost
			// several milliseconds a frame, and the sprites already stay inside their lane.
			Lane l = battle.getOriginalLanes().get(lane);
			drawWall(g, lane, l);
			List<VisualTitan> list = new ArrayList<>(visuals.get(lane).values());
			list.sort((a, b) -> Double.compare(b.distance, a.distance));
			for (VisualTitan v : list)
			{
				drawTitan(g, lane, v);
			}
			if (l.isLaneLost() && fallenFor[lane] >= 0)
			{
				g.setFill(Color.BLACK.deriveColor(0, 1, 1, Math.min(0.5, fallenFor[lane] * 0.6)));
				g.fillRect(PANEL, laneTop(lane), w - PANEL, laneHeight());
			}
		}
		drawEffects(g);
		g.restore();

		if (selected >= 0 && selected < laneCount && !battle.getOriginalLanes().get(selected).isLaneLost())
		{
			drawSelection(g, laneTop(selected), w);
		}
	}

	private String staticKey(double w, double h)
	{
		StringBuilder b = new StringBuilder(96);
		b.append(w).append('x').append(h).append(battle.getBattlePhase()).append(selected).append(hover);
		for (Lane l : battle.getOriginalLanes())
		{
			int[] c = TurnReport.weaponCounts(l);
			b.append('|').append(l.getLaneWall().getCurrentHealth()).append(l.isLaneLost()).append(l.getDangerLevel())
					.append(',').append(l.getTitans().size()).append(c[0]).append(c[1]).append(c[2]).append(c[3]);
		}
		return b.toString();
	}

	private void drawStatic(GraphicsContext g, double w, double h)
	{
		g.clearRect(0, 0, w, h);
		Image bg = assets.lanes.get(battle.getBattlePhase());
		for (int lane = 0; lane < laneCount; lane++)
		{
			Lane l = battle.getOriginalLanes().get(lane);
			double y0 = laneTop(lane);
			double lh = laneHeight();
			double fw = w - PANEL;

			// Cover-fit the rendered landscape into the lane, keeping the horizon in the upper half.
			double iw = bg.getWidth();
			double ih = bg.getHeight();
			double scale = Math.max(fw / iw, lh / ih);
			double sw = fw / scale;
			double sh = lh / scale;
			double sy = Math.max(0, Math.min(ih - sh, ih * 0.36 - sh * 0.42));
			double sx = (iw - sw) / 2;
			g.drawImage(bg, sx, sy, sw, sh, PANEL, y0, fw, lh);

			// Range marks along the ground.
			double ground = groundY(lane);
			g.setFont(Theme.body(11));
			g.setTextAlign(TextAlignment.CENTER);
			g.setTextBaseline(VPos.TOP);
			for (int d = 10; d <= 90; d += 10)
			{
				double x = distanceX(d);
				g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.45));
				g.fillRect(x, ground + 2, 2, 5);
				g.setFill(Theme.PARCHMENT.deriveColor(0, 1, 1, 0.35));
				g.fillRect(x, ground + 1, 1, 5);
				if (d % 30 == 0 && lh > 90)
				{
					shadowText(g, d + " m", x, ground + 8, Theme.PARCHMENT.deriveColor(0, 1, 1, 0.6));
				}
			}
			for (Weapon wpn : l.getWeapons())
			{
				if (wpn instanceof VolleySpreadCannon && !l.isLaneLost())
				{
					VolleySpreadCannon v = (VolleySpreadCannon) wpn;
					double a = distanceX(v.getMinRange());
					double b = distanceX(v.getMaxRange());
					g.setFill(Theme.BRASS.deriveColor(0, 1, 1, 0.18));
					g.fillRect(a, ground - 2, b - a, 5);
					g.setFill(Theme.BRASS.deriveColor(0, 1, 1, 0.7));
					g.fillRect(a, ground - 3, 2, 7);
					g.fillRect(b, ground - 3, 2, 7);
					break;
				}
			}
			if (lane == hover && lane != selected && !l.isLaneLost())
			{
				g.setFill(Theme.PARCHMENT.deriveColor(0, 1, 1, 0.05));
				g.fillRect(PANEL, y0, fw, lh);
			}
			drawPanel(g, lane);
		}

		// Iron bands between the lanes and down the edge of the side panel.
		for (int lane = 1; lane < laneCount; lane++)
		{
			ironBand(g, 0, Math.round(laneTop(lane)) - 3, w, 6);
		}
		g.setFill(Color.web("#120E0A"));
		g.fillRect(PANEL - 4, 0, 4, h);
		g.setFill(Theme.BRASS.deriveColor(0, 1, 0.75, 1));
		g.fillRect(PANEL - 3, 0, 1, h);
	}

	private void ironBand(GraphicsContext g, double x, double y, double w, double h)
	{
		g.setFill(Color.web("#1A1612"));
		g.fillRect(x, y, w, h);
		g.setFill(Color.web("#5A4F42"));
		g.fillRect(x, y, w, 1);
		g.setFill(Theme.BRASS.deriveColor(0, 1, 0.7, 1));
		g.fillRect(x, y + h / 2, w, 1);
		g.setFill(Color.BLACK);
		g.fillRect(x, y + h - 1, w, 1);
	}

	private void drawSelection(GraphicsContext g, double y, double w)
	{
		double lh = laneHeight();
		g.setStroke(Color.BLACK.deriveColor(0, 1, 1, 0.6));
		g.setLineWidth(4);
		g.strokeRect(PANEL + 2, y + 3, w - PANEL - 5, lh - 6);
		g.setStroke(Theme.BRASS);
		g.setLineWidth(2);
		g.strokeRect(PANEL + 2, y + 3, w - PANEL - 5, lh - 6);
		g.setStroke(Theme.BRASS.deriveColor(0, 1, 1, 0.35));
		g.setLineWidth(1);
		g.strokeRect(PANEL + 6.5, y + 7.5, w - PANEL - 14, lh - 15);
		// Corner studs, like the frames of an old strategy game.
		double[][] corners = { { PANEL + 2, y + 3 }, { w - 3, y + 3 }, { PANEL + 2, y + lh - 3 }, { w - 3, y + lh - 3 } };
		for (double[] c : corners)
		{
			g.setFill(Color.BLACK);
			g.fillOval(c[0] - 5, c[1] - 5, 10, 10);
			g.setFill(new RadialGradient(0, 0, c[0] - 1.5, c[1] - 1.5, 5, false, CycleMethod.NO_CYCLE, new Stop(0, Color
					.web("#FFF1B8")), new Stop(1, Theme.BRASS.darker())));
			g.fillOval(c[0] - 4, c[1] - 4, 8, 8);
		}
		g.setFill(Theme.BRASS);
		g.fillRect(PANEL - 2, y + 3, 4, lh - 6);
	}

	private void drawWall(GraphicsContext g, int lane, Lane l)
	{
		boolean fallen = l.isLaneLost() && fallenFor[lane] >= 0;
		double f = l.getLaneWall().getCurrentHealth() / (double) l.getLaneWall().getBaseHealth();
		int state = fallen ? 3 : f > 0.66 ? 0 : f > 0.33 ? 1 : 2;
		Assets.WallSprite ws = assets.walls[state];
		double sc = wallScale();
		double jitter = wallShake[lane] > 0 ? Math.sin(time * 70) * 3 * wallShake[lane] : 0;
		double dx = wallLeft() - assets.walls[0].left * sc + jitter;
		double dy = groundY(lane) - ws.ground * sc;
		double dw = ws.image.getWidth() * sc;
		double dh = ws.image.getHeight() * sc;

		g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.35));
		g.fillOval(wallLeft() - 4, groundY(lane) - 5, wallRight() - wallLeft() + 26, 10);
		g.drawImage(ws.image, dx, dy, dw, dh);
		if (wallFlash[lane] > 0)
		{
			g.setGlobalAlpha(wallFlash[lane] * 0.55);
			g.drawImage(ws.flash, dx, dy, dw, dh);
			g.setGlobalAlpha(1);
		}
		if (fallen)
		{
			return;
		}

		int[] counts = TurnReport.weaponCounts(l);
		double size = weaponSize();
		for (int type = 0; type < 4; type++)
		{
			if (counts[type] == 0)
			{
				continue;
			}
			double x;
			double y;
			if (type == TurnReport.TRAP)
			{
				// The spike sled sits on the ground at the foot of the wall.
				x = wallRight() - size * 0.12;
				y = groundY(lane) - size * 0.8;
			}
			else
			{
				x = wallRight() - size * 0.45 + jitter;
				y = barrelY(lane, type) - size * 0.57;
			}
			if (builtFlash[lane] > 0)
			{
				g.setFill(new RadialGradient(0, 0, x + size / 2, y + size * 0.55, size * 0.7, false,
						CycleMethod.NO_CYCLE, new Stop(0, Theme.BRASS.deriveColor(0, 1, 1, 0.6 * builtFlash[lane])),
						new Stop(1, Color.TRANSPARENT)));
				g.fillRect(x - size * 0.2, y - size * 0.2, size * 1.4, size * 1.4);
			}
			g.drawImage(assets.weapons[type], x, y, size, size);
			if (counts[type] > 1)
			{
				g.setFont(Theme.display(Math.max(11, size * 0.24)));
				g.setTextAlign(TextAlignment.LEFT);
				g.setTextBaseline(VPos.CENTER);
				shadowText(g, "\u00D7" + counts[type], x + size * 0.82, y + size * 0.42, Theme.BRASS
						.interpolate(Color.WHITE, 0.3));
			}
		}
	}

	private void drawTitan(GraphicsContext g, int lane, VisualTitan v)
	{
		Assets.TitanSprites s = assets.titans[v.kind];
		double h = titanHeight(lane, v.kind);
		double x = titanX(v.kind, v.distance, h) + (v.seed - 0.5) * 10;
		double ground = groundY(lane);
		double alpha = v.alpha * v.fadeIn;
		if (alpha <= 0)
		{
			return;
		}

		int anim;
		double phase;
		if (v.fall >= 0)
		{
			anim = Assets.DEATH;
			phase = Math.min(0.999, v.fall);
		}
		else if (v.attackStart >= 0)
		{
			double p = (time - v.attackStart) / 0.5;
			if (p >= 1)
			{
				v.attackStart = -1;
			}
			anim = Assets.ATTACK;
			phase = Math.max(0, Math.min(0.999, p));
		}
		else if (v.stride > 0.25)
		{
			anim = Assets.WALK;
			phase = v.walk / (Math.PI * 2);
		}
		else
		{
			anim = Assets.IDLE;
			phase = time * 0.7 + v.seed;
		}
		Image[] frames = s.frames[anim];
		double wrapped = phase - Math.floor(phase);
		int frame = Math.min(frames.length - 1, (int) (wrapped * frames.length));

		double scale = h / s.height;
		double size = s.cell * scale;
		double dx = x - s.anchorX * scale;
		double dy = ground - s.anchorY * scale;

		g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.35 * alpha));
		double sw = anim == Assets.DEATH ? h * (0.3 + wrapped * 0.5) : h * 0.32;
		g.fillOval(x - sw / 2, ground - h * 0.02, sw, h * 0.045);
		g.setGlobalAlpha(alpha);
		g.drawImage(frames[frame], dx, dy, size, size);
		if (v.flash > 0)
		{
			g.setGlobalAlpha(alpha * v.flash * 0.85);
			g.drawImage(s.flash[anim][frame], dx, dy, size, size);
		}
		g.setGlobalAlpha(1);

		if (v.fall < 0 && alpha > 0.5)
		{
			double bw = Math.max(28, Math.min(64, h * 0.42));
			double by = ground - h - 12;
			double hf = v.health / (double) Math.max(1, v.maxHealth);
			g.setFill(Color.BLACK);
			g.fillRect(x - bw / 2 - 2, by - 2, bw + 4, 7);
			g.setFill(Color.web("#3A0E0A"));
			g.fillRect(x - bw / 2, by, bw, 3);
			g.setFill(Theme.health(hf));
			g.fillRect(x - bw / 2, by, bw * hf, 3);
			g.setFill(Color.WHITE.deriveColor(0, 1, 1, 0.35));
			g.fillRect(x - bw / 2, by, bw * hf, 1);
		}
	}

	private void drawEffects(GraphicsContext g)
	{
		g.setLineCap(StrokeLineCap.ROUND);
		for (Spike s : spikes)
		{
			double p = (time - s.start) / 0.7;
			double rise = p < 0.25 ? p / 0.25 : p > 0.7 ? 1 - (p - 0.7) / 0.3 : 1;
			g.setFill(Color.web("#3A3631"));
			for (int i = -2; i <= 2; i++)
			{
				double sh = s.height * rise * (1 - Math.abs(i) * 0.22);
				double x = s.x + i * 7;
				g.fillPolygon(new double[] { x - 3.5, x + 3.5, x + (i * 1.5) }, new double[] { s.ground, s.ground,
						s.ground - sh }, 3);
			}
			g.setFill(Theme.PARCHMENT.deriveColor(0, 1, 1, 0.6 * rise));
			g.fillRect(s.x - 1, s.ground - s.height * rise, 2, 4);
		}

		for (Projectile pr : projectiles)
		{
			double p = (time - pr.start) / pr.duration;
			if (p < 0)
			{
				continue;
			}
			double x = lerp(pr.sx, pr.tx, p);
			double y = lerp(pr.sy, pr.ty, p) - pr.arc * 4 * p * (1 - p);
			double pp = Math.max(0, p - 0.12);
			double px = lerp(pr.sx, pr.tx, pp);
			double py = lerp(pr.sy, pr.ty, pp) - pr.arc * 4 * pp * (1 - pp);
			switch (pr.type)
			{
			case TurnReport.SPEAR:
				g.setStroke(Theme.PARCHMENT.deriveColor(0, 1, 1, 0.35));
				g.setLineWidth(1.5);
				g.strokeLine(pr.sx, pr.sy, x, y);
				g.setStroke(Theme.PARCHMENT);
				g.setLineWidth(3);
				g.strokeLine(x - (x - px) * 0.8, y - (y - py) * 0.8, x, y);
				break;
			default:
				g.setStroke(Theme.EMBER.deriveColor(0, 1, 1, 0.55));
				g.setLineWidth(pr.type == TurnReport.VOLLEY ? 2 : 3);
				g.strokeLine(px, py, x, y);
				g.setFill(Color.web("#1E1B18"));
				double r = pr.type == TurnReport.VOLLEY ? 3 : 4;
				g.fillOval(x - r, y - r, r * 2, r * 2);
				break;
			}
		}

		for (Particle p : particles)
		{
			double life = 1 - p.age / p.life;
			switch (p.kind)
			{
			case DUST:
			case SMOKE:
			{
				double s = p.size * (1 + p.age / p.life * 1.8);
				g.setFill(p.color.deriveColor(0, 1, 1, 0.35 * life));
				g.fillOval(p.x - s / 2, p.y - s / 2, s, s);
				break;
			}
			case SPARK:
				g.setStroke(p.color.deriveColor(0, 1, 1, life));
				g.setLineWidth(p.size);
				g.strokeLine(p.x, p.y, p.x - p.vx * 0.03, p.y - p.vy * 0.03);
				break;
			case DEBRIS:
				g.save();
				g.translate(p.x, p.y);
				g.rotate(p.rot * 57 + p.vx);
				g.setFill(p.color.deriveColor(0, 1, 1, Math.min(1, life * 2)));
				g.fillRect(-p.size / 2, -p.size / 2, p.size, p.size * 0.8);
				g.restore();
				break;
			case EMBER:
			{
				double flicker = 0.6 + 0.4 * Math.sin(time * 12 + p.x);
				g.setFill(p.color.deriveColor(0, 1, 1, life * flicker));
				g.fillOval(p.x, p.y, p.size, p.size);
				break;
			}
			default:
				g.setFill(p.color.deriveColor(0, 1, 1, 0.4 * Math.min(1, life * 2) * Math.min(1, p.age * 2)));
				g.fillOval(p.x, p.y, p.size, p.size);
				break;
			}
		}

		g.setTextAlign(TextAlignment.LEFT);
		g.setTextBaseline(VPos.BASELINE);
		for (Floater f : floaters)
		{
			double p = (time - f.start) / f.life;
			double y = f.y - p * 26;
			double a = p < 0.7 ? 1 : 1 - (p - 0.7) / 0.3;
			g.setFont(Theme.display(f.size));
			g.setLineWidth(3);
			g.setStroke(Theme.INK.deriveColor(0, 1, 1, 0.8 * a));
			g.strokeText(f.text, f.x, y);
			g.setFill(f.color.deriveColor(0, 1, 1, a));
			g.fillText(f.text, f.x, y);
		}
	}

	private void drawPanel(GraphicsContext g, int lane)
	{
		double y0 = laneTop(lane);
		double lh = laneHeight();
		double pw = PANEL - 4;
		Lane l = battle.getOriginalLanes().get(lane);
		boolean lost = l.isLaneLost();
		boolean sel = lane == selected && !lost;

		// Carved wood with a darkened lower edge and a bevel.
		g.setFill(woodPattern());
		g.fillRect(0, y0, pw, lh);
		g.setFill(new LinearGradient(0, y0, 0, y0 + lh, false, CycleMethod.NO_CYCLE, new Stop(0, Color.BLACK
				.deriveColor(0, 1, 1, sel ? 0 : 0.15)), new Stop(1, Color.BLACK.deriveColor(0, 1, 1, 0.5))));
		g.fillRect(0, y0, pw, lh);
		if (lost)
		{
			g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.45));
			g.fillRect(0, y0, pw, lh);
		}
		g.setFill(Color.web("#E8C98A").deriveColor(0, 1, 1, 0.25));
		g.fillRect(0, y0, pw, 1);
		g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.6));
		g.fillRect(0, y0 + lh - 1, pw, 1);
		g.setStroke(sel ? Theme.BRASS : Theme.BRASS.deriveColor(0, 0.6, 0.55, 0.7));
		g.setLineWidth(1);
		g.strokeRect(5.5, y0 + 5.5, pw - 11, lh - 11);

		double pad = 16;
		double compact = lh < 130 ? 0.82 : 1;
		double y = y0 + Math.max(11, lh * 0.08);
		g.setTextAlign(TextAlignment.LEFT);
		g.setTextBaseline(VPos.TOP);

		g.setFont(Theme.display(18 * compact));
		shadowText(g, "Wall " + (lane + 1), pad, y, lost ? Theme.MUTED
				: sel ? Color.web("#FFE7A6") : Theme.PARCHMENT);

		// Key hint: a small iron plate with the number key that selects this wall.
		double kx = pw - pad - 18;
		g.setFill(Color.web("#1A1612"));
		g.fillRect(kx, y + 1, 18, 18);
		g.setStroke(Theme.BRASS.deriveColor(0, 1, 0.8, 1));
		g.strokeRect(kx + 0.5, y + 1.5, 17, 17);
		g.setFont(Theme.bodyBold(12));
		g.setTextAlign(TextAlignment.CENTER);
		g.setFill(Theme.PARCHMENT);
		g.fillText(String.valueOf(lane + 1), kx + 9, y + 3);
		g.setTextAlign(TextAlignment.LEFT);

		y += 27 * compact;
		int hp = l.getLaneWall().getCurrentHealth();
		int max = l.getLaneWall().getBaseHealth();
		double f = hp / (double) max;

		if (lost)
		{
			g.setFont(Theme.display(15));
			shadowText(g, "Breached", pad, y, Theme.RUST.interpolate(Theme.PARCHMENT, 0.3));
			g.setFont(Theme.body(12));
			shadowText(g, "No weapons can be placed here", pad, y + 21, Theme.MUTED);
			return;
		}

		// Health in a recessed iron trough.
		double bw = pw - pad * 2;
		g.setFill(Color.web("#0E0B08"));
		g.fillRect(pad - 1, y - 1, bw + 2, 10);
		g.setFill(new LinearGradient(0, y, 0, y + 8, false, CycleMethod.NO_CYCLE, new Stop(0, Theme.health(f)
				.brighter()), new Stop(1, Theme.health(f).darker())));
		g.fillRect(pad, y, Math.max(3, bw * f), 8);
		g.setFill(Color.WHITE.deriveColor(0, 1, 1, 0.25));
		g.fillRect(pad, y, Math.max(3, bw * f), 1);
		y += 13;

		g.setFont(Theme.bodyBold(13 * compact));
		String hpText = String.format("%,d", hp);
		shadowText(g, hpText, pad, y, Theme.PARCHMENT);
		g.setFont(Theme.body(13 * compact));
		shadowText(g, String.format(" / %,d", max), pad + textWidth(hpText, Theme.bodyBold(13 * compact)), y,
				Theme.MUTED);

		y += 19 * compact;
		int titans = l.getTitans().size();
		g.setFont(Theme.body(12.5 * compact));
		shadowText(g, "Danger " + l.getDangerLevel(), pad, y, l.getDangerLevel() > 10 ? Theme.EMBER : Theme.MUTED);
		g.setTextAlign(TextAlignment.RIGHT);
		shadowText(g, titans == 1 ? "1 titan" : titans + " titans", pw - pad, y, Theme.MUTED);
		g.setTextAlign(TextAlignment.LEFT);

		// Four stone sockets holding the weapons built on this wall.
		y += 21 * compact;
		int[] counts = TurnReport.weaponCounts(l);
		double gap = 5;
		double slot = Math.min((bw - gap * 3) / 4, Math.max(22, y0 + lh - y - 12));
		if (slot < 18)
		{
			return;
		}
		for (int type = 0; type < 4; type++)
		{
			double x = pad + type * (slot + gap);
			g.setFill(stonePattern());
			g.fillRect(x, y, slot, slot);
			g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.55));
			g.fillRect(x, y, slot, 2);
			g.fillRect(x, y, 2, slot);
			g.setFill(Color.web("#C9B48A").deriveColor(0, 1, 1, 0.3));
			g.fillRect(x, y + slot - 1, slot, 1);
			g.fillRect(x + slot - 1, y, 1, slot);
			g.setGlobalAlpha(counts[type] > 0 ? 1 : 0.28);
			g.drawImage(assets.weapons[type], x - slot * 0.1, y - slot * 0.08, slot * 1.2, slot * 1.2);
			g.setGlobalAlpha(1);
			if (counts[type] > 0)
			{
				g.setFont(Theme.bodyBold(11));
				g.setTextAlign(TextAlignment.RIGHT);
				g.setTextBaseline(VPos.BOTTOM);
				shadowText(g, String.valueOf(counts[type]), x + slot - 3, y + slot - 1, Color.web("#FFE7A6"));
				g.setTextAlign(TextAlignment.LEFT);
				g.setTextBaseline(VPos.TOP);
			}
		}
	}

	private ImagePattern woodTile;
	private ImagePattern stoneTile;

	private ImagePattern woodPattern()
	{
		if (woodTile == null)
		{
			woodTile = new ImagePattern(assets.wood, 0, 0, 256, 256, false);
		}
		return woodTile;
	}

	private ImagePattern stonePattern()
	{
		if (stoneTile == null)
		{
			stoneTile = new ImagePattern(assets.stone, 0, 0, 128, 128, false);
		}
		return stoneTile;
	}

	/** Text with a one-pixel dark drop shadow, the way old strategy games kept labels legible on art. */
	private static void shadowText(GraphicsContext g, String s, double x, double y, Color color)
	{
		g.setFill(Color.BLACK.deriveColor(0, 1, 1, 0.85 * color.getOpacity()));
		g.fillText(s, x + 1, y + 1);
		g.setFill(color);
		g.fillText(s, x, y);
	}

	private static double textWidth(String s, javafx.scene.text.Font font)
	{
		javafx.scene.text.Text t = new javafx.scene.text.Text(s);
		t.setFont(font);
		return t.getLayoutBounds().getWidth();
	}

	private static double ease(double t)
	{
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}

	private static double lerp(double a, double b, double t)
	{
		return a + (b - a) * t;
	}
}
