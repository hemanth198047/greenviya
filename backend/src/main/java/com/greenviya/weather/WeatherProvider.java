package com.greenviya.weather;

public interface WeatherProvider {
    String id();
    String attribution();
    Forecast fetch(double latitude, double longitude);
}
