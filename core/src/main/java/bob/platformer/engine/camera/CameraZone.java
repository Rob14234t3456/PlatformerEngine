package bob.platformer.engine.camera;

public final class CameraZone {
    public float x;
    public float y;
    public float width;
    public float height;
    public float verticalBias;
    public float zoom;
    public ZoomControl zoomControl = ZoomControl.UPHOLD;
    public boolean hasVerticalBias;
    public boolean hasZoom;
}
