package dev.w22ndc.demo.actions;

import dev.w22ndc.demo.dto.Point;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NavigationTest {
    @Test void shortestVisiblePathClearsWall() throws Exception {
        var start=new Point(4,8);
        var end=new Point(20,8);
        var wall=new Navigation.Box(9,12,5,11);
        var path=Navigation.route(start,end,List.of(wall));
        assertEquals(end,path.getLast());
        assertTrue(path.size()>1);
        for (var point:path) {
            assertFalse(wall.crosses(start,point));
            start=point;
        }
    }
}
