package collectionlog.cardtrader;

import org.junit.Test;

import java.util.List;
import java.util.stream.IntStream;

import static org.junit.Assert.assertEquals;

public class AlbumLayoutTest {
    @Test
    public void theFullAlbumUsesColumnsOneToEight() {
        assertEquals(40, AlbumLayout.perPage(false));
        assertEquals(1, AlbumLayout.slot(0, false));
        assertEquals(8, AlbumLayout.slot(7, false));
        assertEquals(10, AlbumLayout.slot(8, false));
        assertEquals(44, AlbumLayout.slot(39, false));
    }

    @Test
    public void anOpenCardLeavesColumnsOneToFour() {
        assertEquals(20, AlbumLayout.perPage(true));
        assertEquals(4, AlbumLayout.slot(3, true));
        assertEquals(10, AlbumLayout.slot(4, true));
        assertEquals(40, AlbumLayout.slot(19, true));
    }

    @Test
    public void tabsAreInTheFirstColumn() {
        assertEquals(List.of(0, 9, 18, 27, 36), IntStream.range(0, 5).mapToObj(AlbumLayout::tabSlot).toList());
    }

    @Test
    public void pages() {
        assertEquals(1, AlbumLayout.pages(0, false));
        assertEquals(1, AlbumLayout.pages(40, false));
        assertEquals(2, AlbumLayout.pages(41, false));
        assertEquals(3, AlbumLayout.pages(41, true));
    }

    @Test
    public void greenPocketsAlwaysCountEightToARow() {
        assertEquals(List.of(0, 9, 39), flagged(AlbumLayout.greenPockets(List.of(0, 9, 39), false)));
        // Place 5 is the second row, second column
        assertEquals(List.of(3, 9, 35), flagged(AlbumLayout.greenPockets(List.of(3, 5, 19), true)));
        assertEquals(40, AlbumLayout.greenPockets(List.of(), true).size());
    }

    @Test
    public void digits() {
        assertEquals(List.of(1f, 2f), AlbumLayout.digits(2));
        assertEquals(List.of(2f, 1f, 2f), AlbumLayout.digits(12));
        assertEquals(List.of(2f, 9f, 0f), AlbumLayout.digits(90));
    }

    private static List<Integer> flagged(List<Boolean> flags) {
        return IntStream.range(0, flags.size()).filter(flags::get).boxed().toList();
    }
}
