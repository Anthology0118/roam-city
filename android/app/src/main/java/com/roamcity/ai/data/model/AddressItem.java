package com.roamcity.ai.data.model;

import java.io.Serializable;

public class AddressItem implements Serializable {
    public long id;
    public String receiver;
    public String phone;
    public String region;
    public String detail;
    public String tag;
    public boolean isDefault;

    public String getFullAddress() {
        return region + " " + detail;
    }
}
