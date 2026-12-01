package com.roamcity.ai.data.model;

import java.io.Serializable;

public class ExpenseItem implements Serializable {
    public long id;
    public String category; // 交通 / 住宿 / 门票 / 餐饮 / 购物
    public String title;
    public double amount;
    public String date;
}
