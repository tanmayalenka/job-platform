package com.example.jobplatform.service1.client;

import java.util.List;
import java.util.Map;

/** One page from the external API. */
public record ApiPage(List<Map<String, Object>> items, String nextPageToken) {}