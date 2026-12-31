package collectionlog.teleport.data;

public class TeleportSettings {
    /** The most homes a player can have, and all the homes menu has room for. */
    public static final int MAX_HOMES_LIMIT = 18;

    private int maxHomes;
    private int tpCost;
    private boolean interDimensional;
    private int countdownSeconds;

    public TeleportSettings(int maxHomes, int tpCost, boolean interDimensional, int countdownSeconds) {
        this.maxHomes = maxHomes;
        this.tpCost = tpCost;
        this.interDimensional = interDimensional;
        this.countdownSeconds = countdownSeconds;
    }

    public int getMaxHomes() { return maxHomes; }
    public void setMaxHomes(int maxHomes) { this.maxHomes = Math.min(MAX_HOMES_LIMIT, Math.max(0, maxHomes)); }
    public int getTpCost() { return tpCost; }
    public void setTpCost(int tpCost) { this.tpCost = Math.max(0, tpCost); }
    public boolean isInterDimensional() { return interDimensional; }
    public void setInterDimensional(boolean interDimensional) { this.interDimensional = interDimensional; }
    public int getCountdownSeconds() { return countdownSeconds; }
    public void setCountdownSeconds(int countdownSeconds) { this.countdownSeconds = Math.max(0, countdownSeconds); }
}
