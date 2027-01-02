package collectionlog.cardtrader;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * One player's open card album, with a card on the right for the chosen mob. The items are only
 * pictures: {@link CardTraderListener} blocks taking them. What a slot does is decided when it is drawn.
 */
class CardTraderMenu implements InventoryHolder {
    private static final int SIZE = 54;
    // These titles draw the backgrounds
    private static final String ALBUM_TITLE = "\uE116§f\uE16C\uE112\uE16D";
    private static final String CARD_TITLE = "\uE116§f\uE16E\uE112\uE16F";

    private static final int CLOSE_CARD_SLOT = 8;
    private static final int BIG_PICTURE_SLOT = 15;
    private static final int OWNED_SLOT = 16;
    private static final int HEAD_BUTTON_SLOT = 32;
    private static final int EGG_BUTTON_SLOT = 41;
    private static final int BACK_SLOT = 45;
    private static final int RING_SLOT = 46;
    private static final int TOTAL_SLOT = 49;
    private static final int PREVIOUS_SLOT = 52;
    private static final int NEXT_SLOT = 53;

    private enum Tab {
        ALL("All Cards", null),
        READY("Ready to Trade", null),
        COMMON(CardRarity.COMMON.getDisplayName(), CardRarity.COMMON),
        RARE(CardRarity.RARE.getDisplayName(), CardRarity.RARE),
        ULTRA_RARE(CardRarity.ULTRA_RARE.getDisplayName(), CardRarity.ULTRA_RARE);

        private final String displayName;
        private final CardRarity rarity;

        Tab(String displayName, CardRarity rarity) {
            this.displayName = displayName;
            this.rarity = rarity;
        }

        private ItemStack icon(boolean chosen) {
            String key = rarity == null ? name().toLowerCase(Locale.ROOT) : rarity.getKey();
            return CardPictures.describe(CardPictures.trader("tab_" + key + (chosen ? "_on" : "_off")), "§6" + displayName, List.of());
        }
    }

    private final CardTrader trader;
    private final Player player;
    private final Map<Integer, Runnable> actions = new HashMap<>();
    private Inventory inventory;
    private String title;

    private Tab tab = Tab.ALL;
    private CardTrade chosen;
    private int page;
    private BinderCards binder;
    /** What the player had when the menu was last drawn. */
    private CardStock stock;
    private List<CardTrade> shown;

    CardTraderMenu(CardTrader trader, Player player, BinderCards binder) {
        this.trader = trader;
        this.player = player;
        this.binder = binder;
    }

    /** Shows the menu, or draws it again. The window only opens again when the background changes. */
    void open() {
        String newTitle = chosen == null ? ALBUM_TITLE : CARD_TITLE;
        boolean reopen = !newTitle.equals(title) || !isOpen();
        if (reopen) {
            title = newTitle;
            inventory = Bukkit.createInventory(this, SIZE, title);
        } else {
            inventory.clear();
        }
        actions.clear();
        draw();
        if (reopen) {
            player.openInventory(inventory);
        }
    }

    /** Draws the menu again after the Binder was read, if it is still open. */
    void refresh(BinderCards binder) {
        this.binder = binder;
        if (isOpen()) {
            open();
        }
    }

    Player getPlayer() {
        return player;
    }

    boolean isOpen() {
        return inventory != null && player.getOpenInventory().getTopInventory().getHolder() == this;
    }

    /** @return what clicking this slot does, or null */
    Runnable getAction(int slot) {
        return actions.get(slot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    // ── Drawing ───────────────────────────────────────────────────────────────

    private void draw() {
        stock = new CardStock(player, binder);
        shown = findShown();
        int pages = AlbumLayout.pages(shown.size(), chosen != null);
        page = Math.min(page, pages - 1);

        drawTabs(drawCards());
        drawBottomRow(pages);
        if (chosen != null) {
            drawChosenCard();
        }
    }

    private List<CardTrade> findShown() {
        return trader.getTrades().stream().filter(trade -> switch (tab) {
            case ALL -> true;
            case READY -> isReady(trade);
            default -> trade.rarity() == tab.rarity;
        }).toList();
    }

    private boolean isReady(CardTrade trade) {
        return stock.count(trade) >= trader.getPrices().cheapest(trade);
    }

    /** @return the places on this page that get a green pocket */
    private List<Integer> drawCards() {
        List<Integer> ready = new ArrayList<>();
        int perPage = AlbumLayout.perPage(chosen != null);
        List<CardTrade> onPage = shown.subList(page * perPage, Math.min(shown.size(), (page + 1) * perPage));
        for (int place = 0; place < onPage.size(); place++) {
            CardTrade trade = onPage.get(place);
            if (isReady(trade)) {
                ready.add(place);
            }
            set(AlbumLayout.slot(place, chosen != null), albumCard(trade), () -> choose(trade));
            if (trade == chosen) {
                set(RING_SLOT, CardPictures.hideTooltip(CardPictures.withNumbers(
                        CardPictures.guildMenu("ring_shop"), List.of(AlbumLayout.ring(place)))), null);
            }
        }
        return ready;
    }

    private ItemStack albumCard(CardTrade trade) {
        int owned = stock.count(trade);
        ItemStack card = owned > 0 ? CardPictures.withAmount(CardPictures.card(trade), owned) : CardPictures.shadow(trade);
        List<String> lore = cardLore(trade);
        lore.add("");
        lore.add("§eClick to see more");
        return CardPictures.describe(card, cardName(trade), lore);
    }

    private static String cardName(CardTrade trade) {
        return "§6" + trade.mainCard().name();
    }

    private List<String> cardLore(CardTrade trade) {
        List<String> lore = new ArrayList<>();
        lore.add(stockLine(trade));
        for (RewardType type : RewardType.values()) {
            if (trade.reward(type) != null) {
                lore.add("§7" + type.getDisplayName() + ": §e" + cards(trader.getPrices().get(trade, type)));
            }
        }
        return lore;
    }

    private String stockLine(CardTrade trade) {
        return "§7You have: " + stock.describe(List.of(trade));
    }

    private void drawTabs(List<Integer> readyPlaces) {
        for (Tab each : Tab.values()) {
            ItemStack icon = each.icon(each == tab);
            if (each == Tab.ALL) {
                // This one also draws every green pocket
                icon = CardPictures.withFlags(icon, AlbumLayout.greenPockets(readyPlaces, chosen != null));
            }
            set(AlbumLayout.tabSlot(each.ordinal()), icon, () -> {
                tab = each;
                chosen = null;
                page = 0;
                open();
            });
        }
    }

    private void drawBottomRow(int pages) {
        boolean cardOpen = chosen != null;
        set(BACK_SLOT, CardPictures.describe(CardPictures.paper(CardPictures.BACK), cardOpen ? "§6Back" : "§6Close", List.of()),
                cardOpen ? () -> choose(null) : player::closeInventory);

        int total = stock.count(trader.getTrades());
        set(TOTAL_SLOT, CardPictures.describe(CardPictures.withAmount(CardPictures.paper(CardPictures.CARD_PACK), total),
                "§6Your Cards", List.of("§7Cards you can trade: " + stock.describe(trader.getTrades()))), null);

        if (page > 0) {
            set(PREVIOUS_SLOT, CardPictures.describe(CardPictures.paper(CardPictures.PREVIOUS), "§6Previous Page", List.of()),
                    () -> turnTo(page - 1));
        }
        if (page < pages - 1) {
            set(NEXT_SLOT, CardPictures.describe(CardPictures.paper(CardPictures.NEXT), "§6Next Page", List.of()),
                    () -> turnTo(page + 1));
        }
    }

    private void drawChosenCard() {
        set(CLOSE_CARD_SLOT, CardPictures.describe(CardPictures.guildMenu("close"), "§6Back", List.of()), () -> choose(null));

        int owned = stock.count(chosen);
        String name = cardName(chosen);
        List<String> lore = cardLore(chosen);
        set(BIG_PICTURE_SLOT, CardPictures.describe(CardPictures.big(chosen), name, lore), null);
        set(OWNED_SLOT, CardPictures.describe(CardPictures.withAmount(CardPictures.trader("blank"), owned), name, lore), null);

        drawButton(HEAD_BUTTON_SLOT, RewardType.HEAD);
        drawButton(EGG_BUTTON_SLOT, RewardType.EGG);
    }

    /** Four slots with the same text that do the same: the price, the card, the reward and the end of the button. */
    private void drawButton(int firstSlot, RewardType type) {
        if (chosen.reward(type) == null) {
            return;
        }
        CardTrade trade = chosen;
        int price = trader.getPrices().get(trade, type);
        ItemStack reward = trader.getRewards().create(trade, type);
        // Carried cards are used first, then the Binder
        Exchange.Problem problem = stock.count(trade) < price
                ? Exchange.Problem.NOT_ENOUGH_CARDS
                : Exchange.plan(player, trade, Math.min(price, stock.countCarried(trade)), reward).getProblem();

        String name = (problem == null ? "§a" : "§c") + "Trade: " + trade.mob() + " " + type.getDisplayName();
        List<String> lore = new ArrayList<>(List.of("§7Cost: §e" + cards(price), stockLine(trade)));
        if (problem != null) {
            lore.add("§c" + problem.getMessage());
        }

        String picture = problem == null || problem == Exchange.Problem.NO_ROOM ? "trade" : "trade_off";
        List<ItemStack> icons = List.of(
                CardPictures.withNumbers(CardPictures.trader(picture), AlbumLayout.digits(price)),
                CardPictures.card(trade),
                reward != null ? reward : CardPictures.trader("blank"),
                CardPictures.trader("blank"));
        for (int i = 0; i < icons.size(); i++) {
            set(firstSlot + i, CardPictures.describe(icons.get(i), name, lore),
                    () -> trader.getTrading().trade(this, player, trade, type));
        }
    }

    private static String cards(int amount) {
        return amount + (amount == 1 ? " card" : " cards");
    }

    private void set(int slot, ItemStack item, Runnable action) {
        inventory.setItem(slot, item);
        if (action != null) {
            actions.put(slot, action);
        }
    }

    // ── Clicks ────────────────────────────────────────────────────────────────

    /** @param trade the card to open, or null to go back to the full album */
    private void choose(CardTrade trade) {
        // Stay on the page that holds the card the player was looking at
        CardTrade lookingAt = trade != null ? trade : chosen;
        chosen = trade;
        page = Math.max(0, shown.indexOf(lookingAt)) / AlbumLayout.perPage(chosen != null);
        open();
    }

    private void turnTo(int newPage) {
        page = newPage;
        open();
    }
}
