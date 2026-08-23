package bob.platformer.engine.objects.particles.player;

public enum PlayerStates {

    IDLE        ("playerv3/idle/idle"),
    WALKING     ("playerv3/walk/walk"),
    JUMPING     ("playerv3/rise/rise"),
    FALLING     ("playerv3/fall/fall");

    private final String regionName;

    PlayerStates(String regionName) {
        this.regionName = regionName;
    }

    public String getRegionName() {
        return regionName;
    }

}
