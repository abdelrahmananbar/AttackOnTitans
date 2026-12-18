package game.engine.ai;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import game.engine.Action;
import game.engine.ActionType;
import game.engine.Battle;
import game.engine.exceptions.GameActionException;
import game.engine.lanes.Lane;
import game.engine.titans.Titan;
import game.engine.weapons.WeaponRegistry;

/**
 * A lookahead player for {@link Battle}.
 * <p>
 * For every legal move (pass, or buy any affordable weapon for any standing
 * lane) the AI clones the battle, plays the move, then simulates the next
 * {@link #HORIZON} turns with no further purchases. The move whose simulated
 * future scores best under {@link #evaluate(Battle)} is chosen.
 * <p>
 * Titan spawning is deterministic, so the simulation is exact. The search is
 * bounded: at most {@code 1 + lanes * weapons} rollouts of {@code HORIZON}
 * turns each, which keeps a decision well under a frame on any machine.
 */
public final class BattleAI
{
	/** Number of turns simulated after each candidate move. */
	static final int HORIZON = 8;

	private static final int LOST_LANE_PENALTY = 4000;

	private BattleAI()
	{
	}

	public static Action findBestMove(Battle battle) throws IOException
	{
		if (battle.isGameOver())
		{
			return null;
		}

		Action best = new Action(ActionType.PASS_TURN, 0, 0);
		double bestValue = rollout(battle, best);

		for (Action action : legalPurchases(battle))
		{
			double value = rollout(battle, action);
			if (value > bestValue)
			{
				bestValue = value;
				best = action;
			}
		}
		return best;
	}

	static List<Action> legalPurchases(Battle battle)
	{
		List<Action> actions = new ArrayList<>();
		List<Lane> lanes = battle.getOriginalLanes();
		for (int i = 0; i < lanes.size(); i++)
		{
			if (lanes.get(i).isLaneLost())
			{
				continue;
			}
			for (WeaponRegistry weapon : battle.getWeaponFactory().getWeaponShop().values())
			{
				if (weapon.getPrice() <= battle.getResourcesGathered())
				{
					actions.add(new Action(ActionType.PURCHASE_WEAPON, i, weapon.getCode()));
				}
			}
		}
		return actions;
	}

	private static double rollout(Battle battle, Action action) throws IOException
	{
		Battle sim = battle.deepclon();
		try
		{
			apply(sim, action);
		}
		catch (GameActionException e)
		{
			return Double.NEGATIVE_INFINITY;
		}
		for (int t = 0; t < HORIZON && !sim.isGameOver(); t++)
		{
			sim.passTurn();
		}
		return evaluate(sim);
	}

	private static void apply(Battle battle, Action action) throws GameActionException
	{
		if (action.getType() == ActionType.PASS_TURN)
		{
			battle.passTurn();
		}
		else
		{
			battle.purchaseWeapon(action.getWeaponCode(), battle.getOriginalLanes().get(action.getLane()));
		}
	}

	/**
	 * Higher is better. Rewards kills (score) and banked resources, protects
	 * wall health, punishes lost lanes, and counts unresolved titan health as
	 * a threat so that damage dealt inside the horizon is still valued.
	 */
	static double evaluate(Battle battle)
	{
		double value = battle.getScore() * 4.0 + battle.getResourcesGathered();
		for (Lane lane : battle.getOriginalLanes())
		{
			if (lane.isLaneLost())
			{
				value -= LOST_LANE_PENALTY;
				continue;
			}
			value += lane.getLaneWall().getCurrentHealth() / 4.0;
			for (Titan titan : lane.getTitans())
			{
				value -= titan.getCurrentHealth() * 0.4;
			}
		}
		return value;
	}
}
