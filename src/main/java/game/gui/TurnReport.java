package game.gui;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import game.engine.Battle;
import game.engine.BattlePhase;
import game.engine.lanes.Lane;
import game.engine.titans.Titan;
import game.engine.weapons.PiercingCannon;
import game.engine.weapons.SniperCannon;
import game.engine.weapons.VolleySpreadCannon;
import game.engine.weapons.WallTrap;
import game.engine.weapons.Weapon;

/**
 * What happened during one turn, worked out by comparing the battle before and
 * after the engine ran it. The engine resolves a turn in one call; this report
 * lets the battlefield replay it as movement, gunfire, kills and wall damage.
 */
final class TurnReport
{
	/** Weapon type indices used across the GUI, matching the shop codes minus one. */
	static final int SHELL = 0, SPEAR = 1, VOLLEY = 2, TRAP = 3;

	static final class TitanState
	{
		final Titan titan;
		final int distance;
		final int health;
		final int speed;

		TitanState(Titan titan)
		{
			this.titan = titan;
			this.distance = titan.getDistance();
			this.health = titan.getCurrentHealth();
			this.speed = titan.getSpeed();
		}
	}

	static final class Snapshot
	{
		final List<Map<Titan, TitanState>> titans = new ArrayList<>();
		final int[] wall;
		final boolean[] lost;
		final int[][] weapons;
		final int score;
		final int resources;
		final int turn;
		final BattlePhase phase;

		Snapshot(Battle battle)
		{
			List<Lane> lanes = battle.getOriginalLanes();
			wall = new int[lanes.size()];
			lost = new boolean[lanes.size()];
			weapons = new int[lanes.size()][];
			for (int i = 0; i < lanes.size(); i++)
			{
				Lane lane = lanes.get(i);
				Map<Titan, TitanState> map = new IdentityHashMap<>();
				for (Titan t : lane.getTitans())
				{
					map.put(t, new TitanState(t));
				}
				titans.add(map);
				wall[i] = lane.getLaneWall().getCurrentHealth();
				lost[i] = lane.isLaneLost();
				weapons[i] = weaponCounts(lane);
			}
			score = battle.getScore();
			resources = battle.getResourcesGathered();
			turn = battle.getNumberOfTurns();
			phase = battle.getBattlePhase();
		}
	}

	static final class Hit
	{
		final Titan titan;
		final int damage;
		final int distance;
		final boolean killed;
		final List<Integer> weaponTypes;

		Hit(Titan titan, int damage, int distance, boolean killed, List<Integer> weaponTypes)
		{
			this.titan = titan;
			this.damage = damage;
			this.distance = distance;
			this.killed = killed;
			this.weaponTypes = weaponTypes;
		}
	}

	static final class LaneReport
	{
		final List<Hit> hits = new ArrayList<>();
		final List<Titan> spawned = new ArrayList<>();
		final List<Titan> attackers = new ArrayList<>();
		/** Distance of every titan that started the turn on the field, after moving. */
		final Map<Titan, Integer> movedTo = new IdentityHashMap<>();
		int wallDamage;
		boolean fell;
		int purchasedType = -1;
	}

	final Snapshot before;
	final Snapshot after;
	final List<LaneReport> lanes = new ArrayList<>();
	final boolean turnPlayed;

	private TurnReport(Snapshot before, Snapshot after)
	{
		this.before = before;
		this.after = after;
		this.turnPlayed = after.turn != before.turn;

		for (int i = 0; i < before.wall.length; i++)
		{
			lanes.add(compare(i));
		}
	}

	static Snapshot snapshot(Battle battle)
	{
		return new Snapshot(battle);
	}

	static TurnReport between(Snapshot before, Battle battle)
	{
		return new TurnReport(before, new Snapshot(battle));
	}

	boolean phaseChanged()
	{
		return before.phase != after.phase;
	}

	int resourcesEarned()
	{
		return after.score - before.score;
	}

	private LaneReport compare(int lane)
	{
		LaneReport r = new LaneReport();
		Map<Titan, TitanState> was = before.titans.get(lane);
		Map<Titan, TitanState> now = after.titans.get(lane);
		int[] weaponsBefore = before.weapons[lane];
		int[] weaponsNow = after.weapons[lane];

		for (int type = 0; type < 4; type++)
		{
			if (weaponsNow[type] > weaponsBefore[type])
			{
				r.purchasedType = type;
			}
		}

		// Where each surviving or killed titan stood when the weapons fired.
		for (TitanState s : was.values())
		{
			TitanState n = now.get(s.titan);
			int moved = n != null ? n.distance : Math.max(0, s.distance - s.speed);
			if (s.distance == 0)
			{
				moved = 0;
			}
			r.movedTo.put(s.titan, moved);
		}

		List<TitanState> ranked = new ArrayList<>(was.values());
		ranked.sort((a, b) -> Integer.compare(r.movedTo.get(a.titan), r.movedTo.get(b.titan)));

		for (int rank = 0; rank < ranked.size(); rank++)
		{
			TitanState s = ranked.get(rank);
			TitanState n = now.get(s.titan);
			int distance = r.movedTo.get(s.titan);
			boolean killed = n == null;
			int damage = killed ? s.health : s.health - n.health;
			if (damage <= 0 && !killed)
			{
				continue;
			}
			if (killed && after.lost[lane] && !before.lost[lane])
			{
				// The wall fell this turn; titans on a fallen lane are not drawn.
				continue;
			}
			r.hits.add(new Hit(s.titan, damage, distance, killed, likelyWeapons(weaponsNow, rank, distance)));
		}

		for (TitanState n : now.values())
		{
			if (!was.containsKey(n.titan))
			{
				r.spawned.add(n.titan);
			}
			else if (n.distance == 0)
			{
				r.attackers.add(n.titan);
			}
		}

		r.wallDamage = Math.max(0, before.wall[lane] - after.wall[lane]);
		r.fell = after.lost[lane] && !before.lost[lane];
		return r;
	}

	/** Which of the lane's weapons could have produced a hit, given the engine's targeting rules. */
	private static List<Integer> likelyWeapons(int[] counts, int rank, int distance)
	{
		List<Integer> types = new ArrayList<>();
		if (counts[TRAP] > 0 && distance == 0 && rank == 0)
		{
			types.add(TRAP);
		}
		if (counts[SPEAR] > 0 && rank == 0)
		{
			types.add(SPEAR);
		}
		if (counts[VOLLEY] > 0 && distance >= 20 && distance <= 50)
		{
			types.add(VOLLEY);
		}
		if (counts[SHELL] > 0 && rank < 5)
		{
			types.add(SHELL);
		}
		if (types.isEmpty())
		{
			types.add(SHELL);
		}
		return types;
	}

	static int[] weaponCounts(Lane lane)
	{
		int[] counts = new int[4];
		for (Weapon w : lane.getWeapons())
		{
			counts[typeOf(w)]++;
		}
		return counts;
	}

	static int typeOf(Weapon w)
	{
		if (w instanceof SniperCannon)
		{
			return SPEAR;
		}
		if (w instanceof VolleySpreadCannon)
		{
			return VOLLEY;
		}
		if (w instanceof WallTrap)
		{
			return TRAP;
		}
		if (w instanceof PiercingCannon)
		{
			return SHELL;
		}
		return SHELL;
	}
}
