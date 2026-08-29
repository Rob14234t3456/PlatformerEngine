package bob.platformer.engine;

import bob.platformer.engine.camera.CameraInput;
import bob.platformer.engine.camera.PlayerCamera;
import bob.platformer.engine.menu.Menus;
import bob.platformer.engine.menu.debug.DebuggerMenu;
import bob.platformer.engine.menu.levelEditor.EditorMenu;
import bob.platformer.engine.menu.levelEditor.FilesIOMenu;
import bob.platformer.engine.objects.solids.Solid;
import bob.platformer.engine.objects.particles.player.Player;
import bob.platformer.engine.objects.solids.Solids;
import bob.platformer.engine.physics.PhysicsWorld;
import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.ExtendViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

public class Main extends ApplicationAdapter {

    private Batch batch;
    private ShapeRenderer lineShapeRenderer;
    private ShapeRenderer fillShapeRenderer;
    private BitmapFont font;
    private Viewport viewport;
    private Viewport hudViewport;
    private PlayerCamera playerCamera;
    private CameraInput cameraInput;

    private Player player;

    @Override
    public void create() {

        batch = new SpriteBatch();
        lineShapeRenderer = new ShapeRenderer();
        fillShapeRenderer = new ShapeRenderer();

        font = new BitmapFont(Gdx.files.internal("arial.fnt"));
        font.setUseIntegerPositions(false);
        font.getData().setScale(.0066f);

        viewport = new ExtendViewport(12, 8);
        hudViewport = new ExtendViewport(12, 8);
        playerCamera = new PlayerCamera(viewport);
        cameraInput = new CameraInput(playerCamera, viewport);

        InputMultiplexer multiplexer = new InputMultiplexer();
        multiplexer.addProcessor(cameraInput.getProcessor());
        Gdx.input.setInputProcessor(multiplexer);

        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        player = Player.getInstance();
        player.setPosition(1, 5);

        new DebuggerMenu(viewport, playerCamera);
        new EditorMenu(viewport);
        new FilesIOMenu(playerCamera);

        // test solids
        Solid solid;
        solid = Solids.createSolid();
        solid.addVertex(new Vector2(.5f, .5f));
        solid.addVertex(new Vector2(.5f, 1.5f));
        solid.addVertex(new Vector2(3.5f, 1.5f));
        solid.addVertex(new Vector2(3.5f, .5f));

        Solids.createOscillatingSquare();
    }

    @Override
    public void resize(int width, int height) {
        viewport.update(width, height, true);
        hudViewport.update(width, height, true);
    }

    @Override
    public void render() {
        input();
        logic();
        draw();
    }

    @Override
    public void dispose() {
        batch.dispose();
        lineShapeRenderer.dispose();
        fillShapeRenderer.dispose();
        font.dispose();
        player.dispose();
    }

    private void input () {
        player.controls();
        Menus.controls();
        cameraInput.input();
    }

    private void logic() {
        float delta = Gdx.graphics.getDeltaTime();

        Solids.logic();
        PhysicsWorld physicsWorld = PhysicsWorld.getInstance();
        physicsWorld.syncSolids(Solids.getInstance().getSolids());
        physicsWorld.step(delta);

        playerCamera.update(delta);
    }

    private void draw() {
        ScreenUtils.clear(Color.GRAY);
        viewport.apply();
        drawWorld(viewport, fillShapeRenderer, lineShapeRenderer, batch, font, playerCamera, player);

        hudViewport.apply();
        drawHud(hudViewport, lineShapeRenderer, batch, font);
    }

    static void drawWorld(Viewport viewport, ShapeRenderer fillShapeRenderer,
                          ShapeRenderer lineShapeRenderer, Batch batch, BitmapFont font,
                          PlayerCamera playerCamera, Player player) {
        batch.setProjectionMatrix(viewport.getCamera().combined);
        fillShapeRenderer.setProjectionMatrix(viewport.getCamera().combined);
        lineShapeRenderer.setProjectionMatrix(viewport.getCamera().combined);

        fillShapeRenderer.begin(ShapeRenderer.ShapeType.Filled);
        Solids.drawFill(fillShapeRenderer);
        fillShapeRenderer.end();

        lineShapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        Solids.drawWireframe(lineShapeRenderer);
        playerCamera.drawDebug(lineShapeRenderer);
        Menus.drawWorldShapes(viewport, lineShapeRenderer, font);
        lineShapeRenderer.end();

        batch.begin();
        batch.setColor(Color.WHITE);
        player.draw(batch);
        Menus.drawWorldText(batch, viewport, font);
        batch.end();
    }

    static void drawHud(Viewport hudViewport, ShapeRenderer shapeRenderer, Batch batch, BitmapFont font) {
        shapeRenderer.setProjectionMatrix(hudViewport.getCamera().combined);
        shapeRenderer.begin(ShapeRenderer.ShapeType.Line);
        Menus.drawShapes(hudViewport, shapeRenderer, font);
        shapeRenderer.end();

        batch.setProjectionMatrix(hudViewport.getCamera().combined);
        batch.begin();
        Menus.drawText(batch, hudViewport, font);
        batch.end();
    }

}
