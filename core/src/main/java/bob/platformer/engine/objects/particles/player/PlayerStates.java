package bob.platformer.engine.objects.particles.player;

public enum PlayerStates {

    IDLE        ("playerv2/idle/idle"),
    WALKING     ("playerv2/walking/walking"),
    JUMPING     ("playerv2/jumping/jumping"),
    FALLING     ("playerv2/falling/falling");

    private final String regionName;

    PlayerStates(String regionName) {
        this.regionName = regionName;
    }

    public String getRegionName() {
        return regionName;
    }

}
