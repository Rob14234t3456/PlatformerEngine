package bob.platformer.engine.lwjgl3;

import com.badlogic.gdx.tools.texturepacker.TexturePacker;

public class Packer {

    public static void main(String[] args) {
        TexturePacker.process("assets/sprites", "assets/packs", "pack");
    }

}
