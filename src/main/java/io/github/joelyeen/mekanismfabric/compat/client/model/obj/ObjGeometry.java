package io.github.joelyeen.mekanismfabric.compat.client.model.obj;

import java.util.Set;
import net.minecraft.client.resources.model.geometry.UnbakedGeometry;

/** Unbaked geometry originating from a Wavefront OBJ model. */
public interface ObjGeometry extends UnbakedGeometry {

    Set<String> getRootComponentNames();
}
