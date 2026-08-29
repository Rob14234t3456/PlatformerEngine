package bob.platformer.engine.objects.particles.player;

public enum PlayMode {

    NORMAL {
        @Override
        int[] sequence(int frameCount) {
            return forward(frameCount);
        }

        @Override
        boolean loops() {
            return false;
        }
    },

    LOOP {
        @Override
        int[] sequence(int frameCount) {
            return forward(frameCount);
        }

        @Override
        boolean loops() {
            return true;
        }
    },

    LOOP_PINGPONG {
        @Override
        int[] sequence(int frameCount) {
            if (frameCount == 1) {
                return forward(frameCount);
            }
            int[] sequence = new int[(2 * frameCount) - 2];
            for (int i = 0; i < frameCount; i++) {
                sequence[i] = i;
            }
            for (int i = frameCount; i < sequence.length; i++) {
                sequence[i] = (2 * frameCount) - 2 - i;
            }
            return sequence;
        }

        @Override
        boolean loops() {
            return true;
        }
    };

    abstract int[] sequence(int frameCount);

    abstract boolean loops();

    private static int[] forward(int frameCount) {
        int[] sequence = new int[frameCount];
        for (int i = 0; i < frameCount; i++) {
            sequence[i] = i;
        }
        return sequence;
    }

}
