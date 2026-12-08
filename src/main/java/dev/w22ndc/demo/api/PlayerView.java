package dev.w22ndc.demo.api;

import dev.w22ndc.demo.dto.Observation;
import dev.w22ndc.demo.dto.Observation.*;
import java.io.IOException;
import java.util.List;

/** Fresh information available through the player's radio network. */
public interface PlayerView {
    Observation observe(String locator) throws IOException, InterruptedException;
    List<Observation> observations() throws IOException, InterruptedException;
    List<Unit> availableUnits() throws IOException, InterruptedException;
    List<Pile> visiblePiles() throws IOException, InterruptedException;
    Vehicle vehicle(String unitId) throws IOException, InterruptedException;
}
