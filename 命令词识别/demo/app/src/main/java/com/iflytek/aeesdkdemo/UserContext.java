package com.iflytek.aeesdkdemo;

public class UserContext {

    private String name;
    private int id;


    public UserContext(int id, String name) {
        this.name = name;
        this.id = id;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    @Override
    public String toString() {
        return "UsrContext{" +
                "name='" + name + '\'' +
                ", id=" + id +
                '}';
    }
}
