package com.BookMyShow.bookmyshow.dto;

import java.util.List;

public record CancelSeatsRequest(List<Long> seatIds) {}
