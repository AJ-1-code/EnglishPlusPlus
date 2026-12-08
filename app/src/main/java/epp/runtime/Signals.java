package epp.runtime;

import epp.value.EppValue;

public final class Signals {

    private Signals() {}

    public static class Leave extends RuntimeException {
        public Leave() {
            super(null, null, false, false);
        }
    }

    public static class Skip extends RuntimeException {
        public Skip() {
            super(null, null, false, false);
        }
    }

    public static class GiveBack extends RuntimeException {
        public final EppValue value;

        public GiveBack(EppValue value) {
            super(null, null, false, false);
            this.value = value;
        }
    }

    public static class End extends RuntimeException {
        public End() {
            super(null, null, false, false);
        }
    }
}