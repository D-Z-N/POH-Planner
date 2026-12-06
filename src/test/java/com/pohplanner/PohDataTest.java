package com.pohplanner;

import com.google.gson.Gson;
import com.pohplanner.data.PohDataService;
import com.pohplanner.data.PohRoom;
import java.util.List;
import org.junit.Assert;
import org.junit.Test;

public class PohDataTest
{
	@Test
	public void bundledPohDataLoadsCleanly()
	{
		PohDataService service = new PohDataService(new Gson());
		service.load();
		List<PohRoom> rooms = service.getRooms();
		Assert.assertFalse("Expected bundled POH rooms to be non-empty", rooms.isEmpty());
	}
}
