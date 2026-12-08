package com.egakh.familytree.map;

import java.util.List;

/** A web map that shows Family Tree's markers. An empty list takes them all off the map. */
public interface MapLayer {
    void show(List<PetMarkers.Marker> markers);

    void stop();
}
