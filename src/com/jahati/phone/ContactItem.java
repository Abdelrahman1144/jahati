package com.jahati.phone;

public class ContactItem {
    public final long id;
    public final String name;
    public final String number;
    public final String photoUri;

    public ContactItem(long id, String name, String number, String photoUri) {
        this.id = id;
        this.name = name;
        this.number = number;
        this.photoUri = photoUri;
    }

    public String display() {
        return name == null || name.trim().isEmpty() ? number : name;
    }
}
