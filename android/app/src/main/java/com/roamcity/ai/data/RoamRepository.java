package com.roamcity.ai.data;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.roamcity.ai.data.model.*;
import com.roamcity.ai.security.CryptoVault;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class RoamRepository {
    private static volatile RoamRepository instance;
    private final Context context;
    private final RoamDbHelper dbHelper;
    private final Gson gson = new Gson();
    private final SharedPreferences prefs;

    private final List<Spot> spots = new ArrayList<>();
    private final Map<String, Spot> spotMap = new HashMap<>();
    private final List<GuideChunk> seedGuides = new ArrayList<>();
    private final List<Product> products = new ArrayList<>();
    private final List<TravelNote> seedNotes = new ArrayList<>();
    private final List<DestinationRegion> destinations = new ArrayList<>();
    private final List<CouponItem> coupons = new ArrayList<>();

    private final MutableLiveData<Set<String>> favoriteIdsLive = new MutableLiveData<>(new HashSet<>());
    private final MutableLiveData<Integer> cartCountLive = new MutableLiveData<>(0);
    private final MutableLiveData<ItineraryPlan> activeMapPlanLive = new MutableLiveData<>();

    private RoamRepository(Context ctx) {
        this.context = ctx.getApplicationContext();
        this.dbHelper = new RoamDbHelper(this.context);
        this.prefs = this.context.getSharedPreferences("roam_city_prefs", Context.MODE_PRIVATE);
        loadAssets();
        initCoupons();
        refreshFavorites();
        refreshCartCount();
    }

    public static RoamRepository getInstance(Context ctx) {
        if (instance == null) {
            synchronized (RoamRepository.class) {
                if (instance == null) {
                    instance = new RoamRepository(ctx);
                }
            }
        }
        return instance;
    }

    private <T> List<T> readJsonList(String assetPath, Type type) {
        try (InputStream is = context.getAssets().open(assetPath);
             InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
            List<T> list = gson.fromJson(reader, type);
            return list != null ? list : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private void loadAssets() {
        spots.clear();
        spots.addAll(readJsonList("spots_data.json", new TypeToken<List<Spot>>() {}.getType()));
        spotMap.clear();
        for (Spot s : spots) spotMap.put(s.id, s);

        seedGuides.clear();
        seedGuides.addAll(readJsonList("guides_data.json", new TypeToken<List<GuideChunk>>() {}.getType()));

        products.clear();
        products.addAll(readJsonList("products_data.json", new TypeToken<List<Product>>() {}.getType()));

        seedNotes.clear();
        seedNotes.addAll(readJsonList("notes_data.json", new TypeToken<List<TravelNote>>() {}.getType()));

        destinations.clear();
        destinations.addAll(readJsonList("destinations_data.json", new TypeToken<List<DestinationRegion>>() {}.getType()));
    }

    private void initCoupons() {
        CouponItem c1 = new CouponItem();
        c1.id = "cpn_new"; c1.title = "新人文旅专享券"; c1.threshold = 99; c1.discount = 15;
        c1.expireDate = "2026-12-31"; c1.desc = "商城全品类满 ¥99 立减 ¥15";
        CouponItem c2 = new CouponItem();
        c2.id = "cpn_gear"; c2.title = "户外装备满减券"; c2.threshold = 199; c2.discount = 35;
        c2.expireDate = "2026-12-31"; c2.desc = "满 ¥199 减 ¥35，可叠加闪购价";
        CouponItem c3 = new CouponItem();
        c3.id = "cpn_vip"; c3.title = "漫游会员无门槛券"; c3.threshold = 30; c3.discount = 10;
        c3.expireDate = "2026-12-31"; c3.desc = "满 ¥30 立减 ¥10";
        coupons.add(c1); coupons.add(c2); coupons.add(c3);
    }

    public List<Spot> getAllSpots() { return spots; }
    public Spot getSpotById(String id) { return spotMap.get(id); }
    public List<Product> getAllProducts() { return products; }
    public Product getProductById(String id) {
        for (Product p : products) if (p.id.equals(id)) return p;
        return null;
    }
    public List<DestinationRegion> getDestinations() { return destinations; }
    public List<CouponItem> getCoupons() { return coupons; }
    public SharedPreferences getPrefs() { return prefs; }
    public LiveData<Set<String>> getFavoriteIdsLive() { return favoriteIdsLive; }
    public LiveData<Integer> getCartCountLive() { return cartCountLive; }
    public LiveData<ItineraryPlan> getActiveMapPlanLive() { return activeMapPlanLive; }
    public void setActiveMapPlan(ItineraryPlan plan) { activeMapPlanLive.postValue(plan); }

    public List<GuideChunk> getAllGuides() {
        List<GuideChunk> all = new ArrayList<>(seedGuides);
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, guide_id, guide_title, category, section_title, content FROM custom_guides ORDER BY rowid DESC", null)) {
            while (c.moveToNext()) {
                GuideChunk gc = new GuideChunk();
                gc.id = c.getString(0);
                gc.guide_id = c.getString(1);
                gc.guide_title = c.getString(2);
                gc.category = c.getString(3);
                gc.section_title = c.getString(4);
                gc.content = c.getString(5);
                all.add(0, gc);
            }
        }
        return all;
    }

    public void ingestCustomGuide(String title, String category, String content) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        String gid = "custom-" + UUID.randomUUID().toString().substring(0, 8);
        String[] parts = content.trim().split("\\n\\s*\\n+");
        db.beginTransaction();
        try {
            for (int i = 0; i < parts.length; i++) {
                String block = parts[i].trim();
                if (block.isEmpty()) continue;
                String secTitle = "实用贴士";
                String body = block;
                if (block.startsWith("#")) {
                    int nl = block.indexOf('\n');
                    if (nl > 0) {
                        secTitle = block.substring(0, nl).replace("#", "").trim();
                        body = block.substring(nl + 1).trim();
                    }
                }
                ContentValues cv = new ContentValues();
                cv.put("id", gid + "-" + (i + 1));
                cv.put("guide_id", gid);
                cv.put("guide_title", title);
                cv.put("category", category);
                cv.put("section_title", secTitle);
                cv.put("content", body);
                db.insert("custom_guides", null, cv);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ---- Favorites ----
    public void refreshFavorites() {
        Set<String> set = new HashSet<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT spot_id FROM favorites", null)) {
            while (c.moveToNext()) set.add(c.getString(0));
        }
        favoriteIdsLive.postValue(set);
    }

    public boolean toggleFavorite(String spotId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        Set<String> cur = new HashSet<>(favoriteIdsLive.getValue() != null ? favoriteIdsLive.getValue() : new HashSet<>());
        boolean added;
        if (cur.contains(spotId)) {
            db.delete("favorites", "spot_id=?", new String[]{spotId});
            cur.remove(spotId);
            added = false;
        } else {
            ContentValues cv = new ContentValues();
            cv.put("spot_id", spotId);
            cv.put("created_at", System.currentTimeMillis());
            db.insertWithOnConflict("favorites", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            cur.add(spotId);
            added = true;
        }
        favoriteIdsLive.postValue(cur);
        return added;
    }

    // ---- Cart & Shop Orders ----
    public void refreshCartCount() {
        int total = 0;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT SUM(count) FROM cart", null)) {
            if (c.moveToFirst()) total = c.getInt(0);
        }
        cartCountLive.postValue(total);
    }

    public void addToCart(Product p, String spec, int count) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, count FROM cart WHERE product_id=? AND spec=?", new String[]{p.id, spec})) {
            if (c.moveToFirst()) {
                long rowId = c.getLong(0);
                int curCount = c.getInt(1);
                ContentValues cv = new ContentValues();
                cv.put("count", curCount + count);
                db.update("cart", cv, "id=?", new String[]{String.valueOf(rowId)});
                refreshCartCount();
                return;
            }
        }
        ContentValues cv = new ContentValues();
        cv.put("product_id", p.id);
        cv.put("title", p.title);
        cv.put("spec", spec);
        cv.put("image", p.image);
        cv.put("price", p.price);
        cv.put("count", count);
        cv.put("selected", 1);
        db.insert("cart", null, cv);
        refreshCartCount();
    }

    public List<CartItem> getCartItems() {
        List<CartItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, product_id, title, spec, image, price, count, selected FROM cart ORDER BY id DESC", null)) {
            while (c.moveToNext()) {
                CartItem item = new CartItem();
                item.rowId = c.getLong(0);
                item.productId = c.getString(1);
                item.title = c.getString(2);
                item.spec = c.getString(3);
                item.image = c.getString(4);
                item.price = c.getInt(5);
                item.count = c.getInt(6);
                item.selected = c.getInt(7) == 1;
                list.add(item);
            }
        }
        return list;
    }

    public void updateCartItem(long rowId, int count, boolean selected) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (count <= 0) {
            db.delete("cart", "id=?", new String[]{String.valueOf(rowId)});
        } else {
            ContentValues cv = new ContentValues();
            cv.put("count", count);
            cv.put("selected", selected ? 1 : 0);
            db.update("cart", cv, "id=?", new String[]{String.valueOf(rowId)});
        }
        refreshCartCount();
    }

    public void removeCartSelected() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.delete("cart", "selected=1", null);
        refreshCartCount();
    }

    public ShopOrder createShopOrder(AddressItem addr, List<CartItem> items, int discount, String payMethod, boolean clearSelectedCart) {
        int rawTotal = 0;
        StringBuilder summary = new StringBuilder();
        for (int i = 0; i < items.size(); i++) {
            CartItem it = items.get(i);
            rawTotal += it.price * it.count;
            if (i > 0) summary.append("、");
            summary.append(it.title).append("×").append(it.count);
        }
        int finalAmount = Math.max(1, rawTotal - discount);
        ShopOrder order = new ShopOrder();
        order.orderNo = "RC" + System.currentTimeMillis() % 100000000L;
        order.receiver = addr.receiver;
        order.phone = addr.phone;
        order.address = addr.getFullAddress();
        order.itemsSummary = summary.toString();
        order.coverImage = items.isEmpty() ? "gugong.webp" : items.get(0).image;
        order.totalAmount = finalAmount;
        order.discountAmount = discount;
        order.status = "待发货";
        order.payMethod = payMethod;
        order.trackingNo = "SF" + (1000000000L + (System.currentTimeMillis() % 899999999L));
        order.createdAt = nowStr();
        order.items = items;

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("order_no", order.orderNo);
            cv.put("receiver", order.receiver);
            cv.put("phone", order.phone);
            cv.put("address", order.address);
            cv.put("items_summary", order.itemsSummary);
            cv.put("cover_image", order.coverImage);
            cv.put("total_amount", order.totalAmount);
            cv.put("discount_amount", order.discountAmount);
            cv.put("status", order.status);
            cv.put("pay_method", order.payMethod);
            cv.put("tracking_no", order.trackingNo);
            cv.put("created_at", order.createdAt);
            cv.put("items_json", gson.toJson(items));
            db.insert("shop_orders", null, cv);

            if (clearSelectedCart) {
                db.delete("cart", "selected=1", null);
            }

            ContentValues exp = new ContentValues();
            exp.put("category", "购物");
            exp.put("title", "文旅商城：" + (items.isEmpty() ? "严选商品" : items.get(0).title));
            exp.put("amount", (double) finalAmount);
            exp.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date()));
            db.insert("expenses", null, exp);

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        if (clearSelectedCart) refreshCartCount();
        return order;
    }

    public List<ShopOrder> getShopOrders() {
        List<ShopOrder> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT order_no, receiver, phone, address, items_summary, cover_image, total_amount, discount_amount, status, pay_method, tracking_no, created_at, items_json FROM shop_orders ORDER BY rowid DESC", null)) {
            while (c.moveToNext()) {
                ShopOrder o = new ShopOrder();
                o.orderNo = c.getString(0);
                o.receiver = c.getString(1);
                o.phone = c.getString(2);
                o.address = c.getString(3);
                o.itemsSummary = c.getString(4);
                o.coverImage = c.getString(5);
                o.totalAmount = c.getInt(6);
                o.discountAmount = c.getInt(7);
                o.status = c.getString(8);
                o.payMethod = c.getString(9);
                o.trackingNo = c.getString(10);
                o.createdAt = c.getString(11);
                o.items = gson.fromJson(c.getString(12), new TypeToken<List<CartItem>>() {}.getType());
                list.add(o);
            }
        }
        return list;
    }

    public void updateShopOrderStatus(String orderNo, String status) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", status);
        db.update("shop_orders", cv, "order_no=?", new String[]{orderNo});
    }

    // ---- Addresses ----
    public List<AddressItem> getAddresses() {
        List<AddressItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, receiver, phone, region, detail, tag, is_default FROM addresses ORDER BY is_default DESC, id DESC", null)) {
            while (c.moveToNext()) {
                AddressItem a = new AddressItem();
                a.id = c.getLong(0);
                a.receiver = c.getString(1);
                a.phone = c.getString(2);
                a.region = c.getString(3);
                a.detail = c.getString(4);
                a.tag = c.getString(5);
                a.isDefault = c.getInt(6) == 1;
                list.add(a);
            }
        }
        return list;
    }

    public void saveAddress(AddressItem item) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            if (item.isDefault) {
                ContentValues reset = new ContentValues();
                reset.put("is_default", 0);
                db.update("addresses", reset, null, null);
            }
            ContentValues cv = new ContentValues();
            cv.put("receiver", item.receiver);
            cv.put("phone", item.phone);
            cv.put("region", item.region);
            cv.put("detail", item.detail);
            cv.put("tag", item.tag);
            cv.put("is_default", item.isDefault ? 1 : 0);
            if (item.id > 0) {
                db.update("addresses", cv, "id=?", new String[]{String.valueOf(item.id)});
            } else {
                db.insert("addresses", null, cv);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void deleteAddress(long id) {
        dbHelper.getWritableDatabase().delete("addresses", "id=?", new String[]{String.valueOf(id)});
    }

    // ---- Ticket Orders ----
    public TicketOrder bookTicketOffline(Spot spot, String visitDate, String slot, String ticketType, int count, String name, String phone, String idCard, String email) {
        int unit = "学生票".equals(ticketType) ? Math.round(spot.price * 0.5f) : spot.price;
        TicketOrder order = new TicketOrder();
        order.id = "TK" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        order.spotId = spot.id;
        order.spotName = spot.name;
        order.visitDate = visitDate;
        order.sessionSlot = slot;
        order.ticketType = ticketType;
        order.count = count;
        order.visitorName = name;
        order.phone = phone;
        order.idCardMasked = (idCard != null && idCard.length() >= 8)
                ? idCard.substring(0, 4) + "**********" + idCard.substring(idCard.length() - 4)
                : "";
        order.email = email;
        order.totalPrice = unit * count;
        order.status = "CONFIRMED";
        order.createdAt = nowStr();

        spot.daily_stock = Math.max(0, spot.daily_stock - count);
        saveTicketOrder(order);
        markFootprint(spot.id);
        addExpense("门票", spot.name + " ×" + count, order.totalPrice);
        return order;
    }

    public void saveTicketOrder(TicketOrder order) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", order.id);
        cv.put("spot_id", order.spotId);
        cv.put("spot_name", order.spotName);
        cv.put("visit_date", order.visitDate);
        cv.put("session_slot", order.sessionSlot);
        cv.put("ticket_type", order.ticketType);
        cv.put("count", order.count);
        cv.put("visitor_name", order.visitorName);
        cv.put("phone", order.phone);
        cv.put("id_card_masked", order.idCardMasked);
        cv.put("email", order.email);
        cv.put("total_price", order.totalPrice);
        cv.put("status", order.status);
        cv.put("created_at", order.createdAt);
        db.insertWithOnConflict("ticket_orders", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<TicketOrder> getTicketOrders() {
        List<TicketOrder> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, spot_id, spot_name, visit_date, session_slot, ticket_type, count, visitor_name, phone, id_card_masked, email, total_price, status, created_at FROM ticket_orders ORDER BY rowid DESC", null)) {
            while (c.moveToNext()) {
                TicketOrder o = new TicketOrder();
                o.id = c.getString(0);
                o.spotId = c.getString(1);
                o.spotName = c.getString(2);
                o.visitDate = c.getString(3);
                o.sessionSlot = c.getString(4);
                o.ticketType = c.getString(5);
                o.count = c.getInt(6);
                o.visitorName = c.getString(7);
                o.phone = c.getString(8);
                o.idCardMasked = c.getString(9);
                o.email = c.getString(10);
                o.totalPrice = c.getInt(11);
                o.status = c.getString(12);
                o.createdAt = c.getString(13);
                list.add(o);
            }
        }
        return list;
    }

    public void cancelTicketOrder(String id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", "CANCELLED");
        db.update("ticket_orders", cv, "id=?", new String[]{id});
    }

    // ---- Trips, Expenses & Packing ----
    public void saveTrip(String title, ItineraryPlan plan) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", "TRP" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT));
        cv.put("title", title);
        cv.put("created_at", nowStr());
        cv.put("plan_json", gson.toJson(plan));
        db.insert("trips", null, cv);
    }

    public List<TripRecord> getTrips() {
        List<TripRecord> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, title, created_at, plan_json FROM trips ORDER BY rowid DESC", null)) {
            while (c.moveToNext()) {
                TripRecord t = new TripRecord();
                t.id = c.getString(0);
                t.title = c.getString(1);
                t.createdAt = c.getString(2);
                t.plan = gson.fromJson(c.getString(3), ItineraryPlan.class);
                list.add(t);
            }
        }
        return list;
    }

    public void deleteTrip(String id) {
        dbHelper.getWritableDatabase().delete("trips", "id=?", new String[]{id});
    }

    public void updateTripTitle(String id, String newTitle) {
        if (id == null || newTitle == null || newTitle.trim().isEmpty()) return;
        ContentValues cv = new ContentValues();
        cv.put("title", newTitle.trim());
        dbHelper.getWritableDatabase().update("trips", cv, "id=?", new String[]{id});
    }

    public List<ExpenseItem> getExpenses() {
        List<ExpenseItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, category, title, amount, date FROM expenses ORDER BY id DESC", null)) {
            while (c.moveToNext()) {
                ExpenseItem e = new ExpenseItem();
                e.id = c.getLong(0);
                e.category = c.getString(1);
                e.title = c.getString(2);
                e.amount = c.getDouble(3);
                e.date = c.getString(4);
                list.add(e);
            }
        }
        return list;
    }

    public void addExpense(String category, String title, double amount) {
        ContentValues cv = new ContentValues();
        cv.put("category", category);
        cv.put("title", title);
        cv.put("amount", amount);
        cv.put("date", new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date()));
        dbHelper.getWritableDatabase().insert("expenses", null, cv);
    }

    public void updateExpense(long id, String category, String title, double amount) {
        ContentValues cv = new ContentValues();
        cv.put("category", category);
        cv.put("title", title);
        cv.put("amount", amount);
        dbHelper.getWritableDatabase().update("expenses", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteExpense(long id) {
        dbHelper.getWritableDatabase().delete("expenses", "id=?", new String[]{String.valueOf(id)});
    }

    public List<PackingItem> getPackingItems() {
        List<PackingItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, name, category, checked, related_product_id FROM packing_items ORDER BY checked ASC, id ASC", null)) {
            while (c.moveToNext()) {
                PackingItem p = new PackingItem();
                p.id = c.getLong(0);
                p.name = c.getString(1);
                p.category = c.getString(2);
                p.checked = c.getInt(3) == 1;
                p.relatedProductId = c.getString(4);
                list.add(p);
            }
        }
        return list;
    }

    public void addPackingItem(String name, String category) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("category", category);
        cv.put("checked", 0);
        cv.put("related_product_id", "");
        dbHelper.getWritableDatabase().insert("packing_items", null, cv);
    }

    public void updatePackingItem(long id, String name, String category) {
        ContentValues cv = new ContentValues();
        cv.put("name", name);
        cv.put("category", category);
        dbHelper.getWritableDatabase().update("packing_items", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public void togglePackingItem(long id, boolean checked) {
        ContentValues cv = new ContentValues();
        cv.put("checked", checked ? 1 : 0);
        dbHelper.getWritableDatabase().update("packing_items", cv, "id=?", new String[]{String.valueOf(id)});
    }

    public void deletePackingItem(long id) {
        dbHelper.getWritableDatabase().delete("packing_items", "id=?", new String[]{String.valueOf(id)});
    }

    // ---- Community Notes & Comments ----
    public List<TravelNote> getAllNotes() {
        Set<String> liked = new HashSet<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT note_id FROM liked_notes", null)) {
            while (c.moveToNext()) liked.add(c.getString(0));
        }

        List<TravelNote> list = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT id, title, author, avatar_tag, city, spot_id, category, cover, local_uri, likes, comments_count, date, tags_json, content FROM user_notes ORDER BY rowid DESC", null)) {
            while (c.moveToNext()) {
                TravelNote n = new TravelNote();
                n.id = c.getString(0);
                n.title = c.getString(1);
                n.author = c.getString(2);
                n.avatarTag = c.getString(3);
                n.city = c.getString(4);
                n.spotId = c.getString(5);
                n.category = c.getString(6);
                n.cover = c.getString(7);
                n.localImageUri = c.getString(8);
                n.likes = c.getInt(9);
                n.commentsCount = c.getInt(10);
                n.date = c.getString(11);
                n.tags = gson.fromJson(c.getString(12), new TypeToken<List<String>>() {}.getType());
                n.content = c.getString(13);
                n.isLiked = liked.contains(n.id);
                list.add(n);
            }
        }
        for (TravelNote s : seedNotes) {
            TravelNote copy = gson.fromJson(gson.toJson(s), TravelNote.class);
            copy.isLiked = liked.contains(copy.id);
            if (copy.isLiked) copy.likes += 1;
            list.add(copy);
        }
        return list;
    }

    public void publishNote(String title, String content, String category, String spotId, String localUri, List<String> tags) {
        Spot sp = getSpotById(spotId);
        String userName = prefs.getString("user_name", "漫游旅行家");
        ContentValues cv = new ContentValues();
        cv.put("id", "un_" + UUID.randomUUID().toString().substring(0, 8));
        cv.put("title", title);
        cv.put("author", userName);
        cv.put("avatar_tag", userName.substring(0, 1));
        cv.put("city", sp != null ? sp.city : "中国");
        cv.put("spot_id", spotId);
        cv.put("category", category);
        cv.put("cover", sp != null ? (sp.scene_webp != null ? sp.scene_webp : "gugong.webp") : "gugong.webp");
        cv.put("local_uri", localUri == null ? "" : localUri);
        cv.put("likes", 1);
        cv.put("comments_count", 0);
        cv.put("date", "刚刚");
        cv.put("tags_json", gson.toJson(tags));
        cv.put("content", content);
        dbHelper.getWritableDatabase().insert("user_notes", null, cv);
        if (sp != null) markFootprint(sp.id);
    }

    public boolean toggleNoteLike(String noteId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        boolean exists = false;
        try (Cursor c = db.rawQuery("SELECT 1 FROM liked_notes WHERE note_id=?", new String[]{noteId})) {
            exists = c.moveToFirst();
        }
        if (exists) {
            db.delete("liked_notes", "note_id=?", new String[]{noteId});
            return false;
        } else {
            ContentValues cv = new ContentValues();
            cv.put("note_id", noteId);
            db.insert("liked_notes", null, cv);
            return true;
        }
    }

    public List<NoteComment> getComments(String noteId) {
        List<NoteComment> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id, note_id, author, content, time FROM note_comments WHERE note_id=? ORDER BY id DESC", new String[]{noteId})) {
            while (c.moveToNext()) {
                NoteComment nc = new NoteComment();
                nc.id = c.getLong(0);
                nc.noteId = c.getString(1);
                nc.author = c.getString(2);
                nc.content = c.getString(3);
                nc.time = c.getString(4);
                list.add(nc);
            }
        }
        return list;
    }

    public void addComment(String noteId, String content) {
        String userName = prefs.getString("user_name", "漫游旅行家");
        ContentValues cv = new ContentValues();
        cv.put("note_id", noteId);
        cv.put("author", userName);
        cv.put("content", content);
        cv.put("time", "刚刚");
        dbHelper.getWritableDatabase().insert("note_comments", null, cv);
    }

    // ---- Footprints ----
    public Set<String> getFootprintSpotIds() {
        Set<String> set = new HashSet<>();
        try (Cursor c = dbHelper.getReadableDatabase().rawQuery("SELECT spot_id FROM footprints", null)) {
            while (c.moveToNext()) set.add(c.getString(0));
        }
        return set;
    }

    public void markFootprint(String spotId) {
        if (spotId == null || spotId.isEmpty()) return;
        ContentValues cv = new ContentValues();
        cv.put("spot_id", spotId);
        cv.put("visited_at", new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(new Date()));
        dbHelper.getWritableDatabase().insertWithOnConflict("footprints", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public int getVisitedProvincesCount() {
        Set<String> provs = new HashSet<>();
        for (String sid : getFootprintSpotIds()) {
            Spot s = getSpotById(sid);
            if (s != null && s.city != null && s.city.length() >= 2) {
                provs.add(s.city.substring(0, 2));
            }
        }
        return provs.size();
    }

    private String nowStr() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA).format(new Date());
    }

    // ---- Users (PBKDF2 Local Auth + Remote Sync) ----
    public static class UserAuthResult {
        public boolean ok;
        public String message;
        public long userId;
        public String phone;
        public String username;
        public String nickname;
        public String bio;
    }

    public UserAuthResult registerLocalUser(String phone, String password, String nickname, String bio) {
        UserAuthResult res = new UserAuthResult();
        String cleanPhone = phone != null ? phone.trim() : "";
        String cleanNick = nickname != null ? nickname.trim() : "";
        String cleanBio = (bio != null && !bio.trim().isEmpty()) ? bio.trim() : "探索山河湖海 · 记录每一程风景";
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT id FROM users WHERE phone=?", new String[]{cleanPhone})) {
            if (c.moveToFirst()) {
                res.ok = false;
                res.message = "该手机号已注册，请直接登录";
                return res;
            }
        }
        String salt = CryptoVault.generateSalt();
        String digest = CryptoVault.hashPassword(password, salt);
        String uname = "u_" + cleanPhone;
        ContentValues cv = new ContentValues();
        cv.put("phone", cleanPhone);
        cv.put("username", uname);
        cv.put("nickname", cleanNick);
        cv.put("bio", cleanBio);
        cv.put("password_salt", salt);
        cv.put("password_hash", digest);
        cv.put("role", "USER");
        cv.put("created_at", nowStr());
        long rowId = db.insert("users", null, cv);
        if (rowId <= 0) {
            res.ok = false;
            res.message = "本地账户写入失败";
            return res;
        }
        res.ok = true;
        res.message = "注册成功";
        res.userId = rowId;
        res.phone = cleanPhone;
        res.username = uname;
        res.nickname = cleanNick;
        res.bio = cleanBio;
        return res;
    }

    public UserAuthResult verifyLocalUser(String account, String password) {
        UserAuthResult res = new UserAuthResult();
        String acc = account != null ? account.trim() : "";
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id, phone, username, nickname, bio, password_salt, password_hash FROM users WHERE phone=? OR username=?",
                new String[]{acc, acc})) {
            if (!c.moveToFirst()) {
                res.ok = false;
                res.message = "账号不存在，请先注册或使用默认账号 13800138000";
                return res;
            }
            long uid = c.getLong(0);
            String phone = c.getString(1);
            String uname = c.getString(2);
            String nick = c.getString(3);
            String bio = c.getString(4);
            String salt = c.getString(5);
            String expected = c.getString(6);
            if (!CryptoVault.verifyPassword(password, salt, expected)) {
                res.ok = false;
                res.message = "密码不正确";
                return res;
            }
            res.ok = true;
            res.message = "登录成功";
            res.userId = uid;
            res.phone = phone;
            res.username = uname;
            res.nickname = nick;
            res.bio = bio;
            return res;
        }
    }

    public void upsertRemoteUser(String phone, String username, String nickname, String bio, String rawPasswordIfKnown) {
        if (phone == null || phone.trim().isEmpty()) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        String cleanPhone = phone.trim();
        boolean exists = false;
        try (Cursor c = db.rawQuery("SELECT id FROM users WHERE phone=?", new String[]{cleanPhone})) {
            exists = c.moveToFirst();
        }
        ContentValues cv = new ContentValues();
        cv.put("username", username != null && !username.isEmpty() ? username : "u_" + cleanPhone);
        cv.put("nickname", nickname != null && !nickname.isEmpty() ? nickname : "山河漫游者");
        cv.put("bio", bio != null ? bio : "");
        if (rawPasswordIfKnown != null && !rawPasswordIfKnown.isEmpty()) {
            String salt = CryptoVault.generateSalt();
            cv.put("password_salt", salt);
            cv.put("password_hash", CryptoVault.hashPassword(rawPasswordIfKnown, salt));
        }
        if (exists) {
            db.update("users", cv, "phone=?", new String[]{cleanPhone});
        } else {
            cv.put("phone", cleanPhone);
            if (!cv.containsKey("password_salt")) {
                String salt = CryptoVault.generateSalt();
                cv.put("password_salt", salt);
                cv.put("password_hash", CryptoVault.hashPassword(UUID.randomUUID().toString(), salt));
            }
            cv.put("role", "USER");
            cv.put("created_at", nowStr());
            db.insert("users", null, cv);
        }
    }

    public void updateLocalUserProfile(String phone, String nickname, String bio) {
        if (phone == null || phone.trim().isEmpty()) return;
        ContentValues cv = new ContentValues();
        cv.put("nickname", nickname);
        cv.put("bio", bio);
        dbHelper.getWritableDatabase().update("users", cv, "phone=?", new String[]{phone.trim()});
    }

    // ---- Network Cache (SQLite offline backing store) ----
    public void putNetworkCache(String key, String payloadJson, String sourceUrl) {
        if (key == null || payloadJson == null) return;
        ContentValues cv = new ContentValues();
        cv.put("cache_key", key);
        cv.put("payload_json", payloadJson);
        cv.put("source_url", sourceUrl != null ? sourceUrl : "");
        cv.put("updated_at", System.currentTimeMillis());
        dbHelper.getWritableDatabase().insertWithOnConflict("network_cache", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public String getNetworkCache(String key) {
        if (key == null) return null;
        try (Cursor c = dbHelper.getReadableDatabase().rawQuery(
                "SELECT payload_json FROM network_cache WHERE cache_key=?", new String[]{key})) {
            if (c.moveToFirst()) return c.getString(0);
        }
        return null;
    }

    public synchronized void mergeRemoteSpots(List<Spot> remoteSpots) {
        if (remoteSpots == null || remoteSpots.isEmpty()) return;
        for (Spot remote : remoteSpots) {
            if (remote == null || remote.id == null) continue;
            Spot local = spotMap.get(remote.id);
            if (local != null) {
                local.price = remote.price;
                local.rating = remote.rating;
                local.views = remote.views;
                local.daily_stock = remote.daily_stock;
                if (remote.description != null && !remote.description.isEmpty()) {
                    local.description = remote.description;
                }
            } else {
                if (remote.scene_webp == null || remote.scene_webp.isEmpty()) {
                    remote.scene_webp = remote.scene != null ? remote.scene.replace(".jpg", ".webp") : "gugong.webp";
                }
                spots.add(remote);
                spotMap.put(remote.id, remote);
            }
        }
    }

    // ---- Search History (ListView + SQLite CRUD) ----
    public void recordSearchHistory(String keyword, int resultCount) {
        if (keyword == null || keyword.trim().isEmpty()) return;
        String kw = keyword.trim();
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("search_history", "keyword=?", new String[]{kw});
            ContentValues cv = new ContentValues();
            cv.put("keyword", kw);
            cv.put("result_count", resultCount);
            cv.put("searched_at", nowStr());
            db.insert("search_history", null, cv);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public List<SearchHistoryItem> getSearchHistory() {
        List<SearchHistoryItem> list = new ArrayList<>();
        try (Cursor c = dbHelper.getReadableDatabase().rawQuery(
                "SELECT id, keyword, result_count, searched_at FROM search_history ORDER BY id DESC LIMIT 20", null)) {
            while (c.moveToNext()) {
                SearchHistoryItem it = new SearchHistoryItem();
                it.id = c.getLong(0);
                it.keyword = c.getString(1);
                it.resultCount = c.getInt(2);
                it.searchedAt = c.getString(3);
                list.add(it);
            }
        }
        return list;
    }

    public void deleteSearchHistory(long id) {
        dbHelper.getWritableDatabase().delete("search_history", "id=?", new String[]{String.valueOf(id)});
    }

    public void clearSearchHistory() {
        dbHelper.getWritableDatabase().delete("search_history", null, null);
    }
}
