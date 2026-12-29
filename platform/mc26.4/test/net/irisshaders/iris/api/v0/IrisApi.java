package net.irisshaders.iris.api.v0;

/** Test double for the optional Iris API accessed through reflection. */
public final class IrisApi {
    private static final IrisApi INSTANCE = new IrisApi();
    private Boolean active;

    private IrisApi() {}

    public static IrisApi getInstance() {
        return INSTANCE;
    }

    public void setActive(Boolean value) {
        active = value;
    }

    public boolean isShaderPackInUse() {
        if (active == null) throw new IllegalStateException("Iris is restarting");
        return active;
    }
}
