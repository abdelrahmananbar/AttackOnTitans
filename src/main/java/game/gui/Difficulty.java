package game.gui;

/** Starting conditions for a battle, matching the original course specification. */
public enum Difficulty
{
	EASY("Easy", 3, 250), HARD("Hard", 5, 125);

	public static final int SPAWN_DISTANCE = 90;

	final String label;
	final int lanes;
	final int resourcesPerLane;

	Difficulty(String label, int lanes, int resourcesPerLane)
	{
		this.label = label;
		this.lanes = lanes;
		this.resourcesPerLane = resourcesPerLane;
	}

	int startingResources()
	{
		return lanes * resourcesPerLane;
	}

	String detail()
	{
		return lanes + " walls, " + startingResources() + " resources";
	}
}
