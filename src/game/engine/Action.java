package game.engine;

import game.engine.lanes.Lane;

public class Action {
	 private ActionType type;
	    private int lane;
	    private int weaponCode;
	    public Action(ActionType type, int laneIndex, int weaponCode) {
	        this.type = type;
	        this.lane = laneIndex;
	        this.weaponCode = weaponCode;
	    } public ActionType getType() {
	        return type;
	    }

	    public void setType(ActionType type) {
	        this.type = type;
	    }

	    public int getLane() {
	        return lane;
	    }

	    public void setLane(int laneIndex) {
	        this.lane = laneIndex;
	    }

	    public int getWeaponCode() {
	        return weaponCode;
	    }

	    public void setWeaponCode(int weaponCode) {
	        this.weaponCode = weaponCode;
	    }
}
