package io.github.nomberonefrans.vizurium;

/** Only programs privately owned by a planned CompositeRenderer may omit the pre-draw barrier. */
public interface RasterProgram {
    void vizurium$setPlainRaster(boolean plain);
    boolean vizurium$isPlainRaster();
    void vizurium$setOmitBarrier(boolean omit);
}
