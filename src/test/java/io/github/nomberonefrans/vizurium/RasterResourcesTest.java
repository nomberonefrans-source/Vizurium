package io.github.nomberonefrans.vizurium;

import org.junit.Test;

import static org.junit.Assert.*;

public class RasterResourcesTest {
    @Test public void textureExtensionsAreEligibleAndUnmodelledMemoryIsConservative() {
        assertTrue(RasterResources.knownExtensions(null));
        assertTrue(RasterResources.knownExtensions("#extension GL_ARB_shader_texture_lod : enable\n"
                + "#  extension GL_ARB_bindless_texture : disable\n"));
        assertFalse(RasterResources.knownExtensions("#extension GL_NV_shader_buffer_store : require"));
        assertFalse(RasterResources.knownExtensions("#extension all : warn"));
        assertFalse(RasterResources.knownExtensions("#extension /* unusual form */ GL_ARB_bindless_texture : enable"));
    }
}
