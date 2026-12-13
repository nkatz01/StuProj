package com.project.biddingSoft.unitTests;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.apache.commons.lang3.reflect.FieldUtils;
import org.junit.jupiter.api.MethodOrderer.OrderAnnotation;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.api.TestInstance.Lifecycle;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.project.biddingSoft.dao.IBidRepo;
import com.project.biddingSoft.dao.ILotRepo;
import com.project.biddingSoft.dao.IUserRepo;
import com.project.biddingSoft.domain.Bid;
import com.project.biddingSoft.domain.Lot;
import com.project.biddingSoft.domain.User;
import com.project.biddingSoft.service.ExceptionsCreateor;
import com.project.biddingSoft.testServices.TestBidService;
import com.project.biddingSoft.testServices.TestLotService;
import com.project.biddingSoft.testServices.TestStorableService;
import com.project.biddingSoft.testServices.TestUserService;
import com.rits.cloning.Cloner;

@TestMethodOrder(OrderAnnotation.class)
@SpringBootTest
@ActiveProfiles("test")
@TestInstance(Lifecycle.PER_CLASS)
public class UnitTests {

	private Cloner cloner = new Cloner();

	@Autowired
	private TestLotService testLotService;
	@Autowired
	private TestBidService testBidService;
	@Autowired
	private TestUserService testUserService;

	@Autowired
	private IUserRepo iUserRepo;
	@Autowired
	private ILotRepo iLotRepo;
	@Autowired
	private IBidRepo iBidrepo;
	@Autowired
	private TestStorableService strblService;

	private static final double ONEINCR = 5.0;
	private static final double TWOINCR = 10.0;
	private static final double THREEINCR = 15.0;

	private Lot lotWithReserve(double reservePrice) {
	    return new Lot.LotBuilder(new HashSet<Bid>())
	            .user(testUserService.getMeSimpleUser())
	            .endTime(Instant.now().plus(Duration.ofDays(1)))
	            .triggerDuration(Duration.ofMinutes(2)).autoExtendDuration(Duration.ofMinutes(5))
	            .timeZone(ZoneId.systemDefault()).biddingIncrement(5.0)
	            .reservePrice(reservePrice).build();
	}

	private void moveClockPastEnd(Lot lot) throws IllegalAccessException {
	    FieldUtils.writeDeclaredField(lot, "clock",
	            Clock.fixed(lot.getExtendedEndtime().plusSeconds(1), ZoneId.systemDefault()), true);
	}
	
	@Test
	void testEqualityOnUsers() {
	    User user1 = testUserService.getMeSimpleUser();
	    User user2 = testUserService.getMeSimpleUser();
	    assertNotEquals(user1, user2);      // two different users

	    user2 = cloner.deepClone(user1);
	    assertFalse(user1 == user2);        // two separate objects in memory...
	    assertEquals(user1, user2);         // ...but the same user

	    iUserRepo.save(user1);
	    assertEquals(user1, user2);         // still the same user after saving, though only user1 has a database id

	    user2.setUsername("anotherName");
	    assertEquals(user1, user2);         // and after one copy changes its details
	}

	@Test
	void testEqualityOnLots() {
		Lot lot1 = testLotService.getMeSimpleLot();// returns a lot packed with a user
		Lot lot2 = testLotService.getMeSimpleLot();
		assertNotEquals(lot1, lot2);
		lot2 = cloner.deepClone(lot1);
		assertEquals(lot1, lot2);
	}

	@Test
	void testEqualityOnBids() {
		Bid bid = testBidService.getOneIncrBidAndPlace();// returns a bid packed with a lot and user
		Bid bid2 = testBidService.getOneIncrBidAndPlace();
		assertNotEquals(bid, bid2);
		bid2 = cloner.deepClone(bid);
		assertEquals(bid, bid2);
	}

	@Test
	void lotStaysFindableInSellersSet_afterABid() {
	    Lot lot = testLotService.getMeSimpleLot();
	    User seller = lot.getUser();
	    assertTrue(seller.createdLotscontainsLot(lot));     // found before the bid
	    lot.placeBid(testBidService.getOneIncrBid(lot));
	    assertTrue(seller.createdLotscontainsLot(lot));     // still found after the bid
	}
	
	@Test
	void testThatCallingEquals_andHashCode_doesntThrowStackOverFlow() {
		User user = testUserService.getMeSimpleUser();
		assertTrue(user.equals(user));
		user.hashCode();
		Lot lot = testLotService.getMeSimpleLot(user);
		assertTrue(lot.equals(lot));
		lot.hashCode();
		Bid bid = testBidService.getOneIncrBid(lot);
		assertTrue(bid.equals(bid));
		bid.hashCode();

	}

	@Test
	void whenLotIsCreated_autowiredAttributes_areSet() throws IllegalAccessException {
		Bid bid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		assertNotNull(FieldUtils.readField(bid.getLot(), "clock", true));
		assertNotNull(FieldUtils.readField(bid.getLot(), "bidSoftExcepFactory", true));

	}

	// testing persistence

	@Test
	void newLot_canBeSavedToDtbs() throws Exception {

		Lot lot = testLotService.getMeSimpleLot();
		iUserRepo.save(lot.getUser());
		assertTrue(iLotRepo.existsById(lot.getId()));

	}

	@Test
	void ableTo_createBid_AddLotToIt_andSaveToDtbs() throws Exception {
		Bid bid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		iUserRepo.save(testLotService.lotsUser(bid.getLot().placeBid(bid)));
		assertTrue(iBidrepo.existsById(bid.getId()));

	}

	@Test
	void deleteBid_leavesLotInDtbs() {
		Bid bid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		Lot lot = bid.getLot();
		iUserRepo.save(testLotService.lotsUser(lot.placeBid(bid)));
		assertTrue(iBidrepo.existsById(bid.getId()));
		iBidrepo.delete(bid);
		assertTrue(iLotRepo.existsById(lot.getId()));
		assertTrue(!iLotRepo.existsById(bid.getId()));
	}

	@Test
	void deleteLot_leavesUserInDtbs() throws IllegalAccessException {
		Bid bid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		Lot lot = bid.getLot();
		iUserRepo.save(testLotService.lotsUser(lot.placeBid(bid)));

		User user = lot.getUser();
		iLotRepo.delete(lot);
		assertTrue(iUserRepo.existsById(user.getId()));

	}

	@Test
	void deleteLot_removesAllRelatedBids() {
		Bid bid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		Lot lot = bid.getLot();
		iUserRepo.save(testLotService.lotsUser(lot.placeBid(bid)));

		assertTrue(iBidrepo.existsById(bid.getId()));
		iLotRepo.delete(lot);
		assertTrue(!iBidrepo.existsById(bid.getId()));
	}

	@Test
	void deleteUser_removesAllRelatedLots() throws IllegalAccessException {
		Bid bid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		Lot lot = bid.getLot();
		iUserRepo.save(testLotService.lotsUser(lot.placeBid(bid)));
		assertTrue(iLotRepo.existsById(lot.getId()));
		iUserRepo.delete(lot.getUser());
		assertTrue(!iLotRepo.existsById(lot.getId()));
		assertTrue(!iBidrepo.existsById(bid.getId()));

	}

	@Test
	void addingSecondBidOnLot_doesntAffectFirstBid_indDtbs() {
		Lot lot = testLotService.getMeSimpleLot();
		Bid bid = testBidService.getOneIncrBid(lot);
		iUserRepo.save(testLotService.lotsUser(lot.placeBid(bid)));

		Bid bid2 = testBidService.getBidBumpedUpByOneIncrMore(lot, bid);
		lot.placeBid(bid2);
		iLotRepo.save(bid.getLot());
		assertEquals(bid.getLot().getId(), lot.getId());

	}

	// testing bidding logic
	@Test
	void whenLotIsCreated_extendedEndTimeEqueals_endTime() throws IllegalAccessException {
		Lot lot = testLotService.getMeSimpleLot();
		assertEquals(FieldUtils.readField(lot, "endTime", true), FieldUtils.readField(lot, "extendedEndtime", true));
	}

	@Test
	void placeBid_beforeStartTime_isRefused() {
	    Lot lot = new Lot.LotBuilder(new HashSet<Bid>())
	            .user(testUserService.getMeSimpleUser())
	            .startTime(Instant.now().plus(Duration.ofDays(1)))
	            .endTime(Instant.now().plus(Duration.ofDays(2)))
	            .triggerDuration(Duration.ofMinutes(2)).autoExtendDuration(Duration.ofMinutes(5))
	            .timeZone(ZoneId.systemDefault()).biddingIncrement(5.0).build();
	    assertThrows(ExceptionsCreateor.LotHasNotStartedException.class,
	            () -> lot.placeBid(testBidService.getOneIncrBid(lot)));
	}
	
	@Test
	void placeBid_equalOrAfterEndTime_ThrowsException() throws IllegalAccessException {
		Lot lot = testLotService.getMeSimpleLot();
		Instant endTime = lot.getEndTime();
		FieldUtils.writeDeclaredField(lot, "clock", Clock.fixed(endTime, ZoneId.systemDefault()), true);
		ExceptionsCreateor.LotHasEndedException exception = assertThrows(ExceptionsCreateor.LotHasEndedException.class,
				() -> {
					lot.placeBid(testBidService.getOneIncrBid(lot));
				});
		String expectedExcepId = "1";
		assertEquals(exception.getId(), expectedExcepId);
		assertEquals("lot endTime is qual or before current time", exception.getCause().getMessage());
	}

	@Test
	void placeBid_whenSomethingUnexpectedGoesWrong_throwsInsteadOfReturningEmpty() throws IllegalAccessException {
	    Lot lot = testLotService.getMeSimpleLot();
	    FieldUtils.writeDeclaredField(lot, "clock", null, true);    // simulate a bug: the lot has no clock
	    assertThrows(NullPointerException.class,
	            () -> lot.placeBid(testBidService.getOneIncrBid(lot)));
	}
	
	@Test
	void placeBidBefore_triggerDuration_EndTimeIsNotExtended() throws IllegalAccessException {
		Lot lot = testLotService.getMeSimpleLot();
		Instant endTime = lot.getEndTime();
		FieldUtils.writeDeclaredField(lot, "clock",
				Clock.fixed(endTime.minus(Duration.ofSeconds(121)), ZoneId.systemDefault()), true);
		lot.placeBid(testBidService.getOneIncrBid(lot));
		assertEquals(endTime, lot.getExtendedEndtime());
	}

	@Test
	void placeBidWithin_triggerDuration_extendsEndTime() throws IllegalAccessException {
		Lot lot = testLotService.getMeSimpleLot();
		Instant endTime = lot.getEndTime();
		FieldUtils.writeDeclaredField(lot, "clock",
				Clock.fixed(endTime.minus(Duration.ofSeconds(119)), ZoneId.systemDefault()), true);
		lot.placeBid(testBidService.getOneIncrBid(lot));
		assertTrue(lot.getExtendedEndtime().compareTo(endTime.plus(Duration.ofMinutes(5))) == 0);

	}

	@Test
	void placeOneBidIncr_bumpsHighestBidUp_byOneIncr() throws Exception {
		Bid prevHighestBid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		Lot lot = prevHighestBid.getLot();
		lot.placeBid(prevHighestBid);
		lot.placeBid(testBidService.getOneIncrBid(lot));
		assertEquals(testBidService.bumpUpOne(prevHighestBid), lot.getHighestBid());
	}

	@Test
	void bidWhenThereIsNoStartingPrice_thatIsLowerThanOneBidIncr_isRefused() {
		Lot lot = testLotService.getMeSimpleLot();
		ExceptionsCreateor.BidTooLow exception = assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			lot.placeBid(testBidService.getArbitraryAmountBid(lot, 4.99));
		});
		String expectedExcepId = "2";
		assertEquals(exception.getId(), expectedExcepId);
	}

	@Test
	void bidWhenThereIsNoStartingPrice_thatIsEqualToOneBidIncr_isAccepted() {
		Bid bid = testBidService.getOneIncrBid(testLotService.getMeSimpleLot());
		bid.getLot().placeBid(bid);
		assertTrue(bid.getLot().contains(bid));

	}

	@Test
	void bidBelowStartingPrice_isRefused() {
		Lot lot = testLotService.getMeLotWithStrtingPrice(7.0);
		ExceptionsCreateor.BidTooLow exception = assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			lot.placeBid(testBidService.getOneIncrBid(lot));
		});
		String expectedExcepId = "2";
		assertEquals(exception.getId(), expectedExcepId);
	}

	@Test
	void bidEqualToStartingPrice_isAccepted() {
		Lot lot = testLotService.getMeLotWithStrtingPrice(ONEINCR);
		assertTrue(lot.placeBid(testBidService.getOneIncrBid(lot)).isPresent());
	}

	@Test
	void bidAboveStartingPrice_highestBidBecomesStartingPrice() {
		Lot lot = testLotService.getMeLotWithStrtingPrice(ONEINCR);
		assertTrue(lot.getHighestBid() == 0.0);
		assertTrue(lot.placeBid(testBidService.getTwoIncrBid(lot)).get().getHighestBid() == lot.getStartingPrice());
	}
	
	@Test
	void firstBid_onLotWithStartingPriceAboveOneIncr_setsHighestBidToStartingPrice() {
	    Lot lot = testLotService.getMeLotWithStrtingPrice(10.0);      // increment is £5
	    lot.placeBid(testBidService.getArbitraryAmountBid(lot, 10.0));
	    assertEquals(10.0, lot.getHighestBid());
	}
	
	@Test
	void placeBid_higherThanCurrentHighestBid_changesLeadingBidder() {
		Lot lot = testLotService.getMeSimpleLot();
		Bid bid1 = testBidService.getOneIncrBid(lot);
		User bidder1 = lot.placeBid(bid1).get().getLeadingBidder();
		assertTrue(bidder1.equals(lot.getLeadingBidder()));
		Bid bid2 = testBidService.getOneIncrBid(lot);

		User bidder2 = lot.placeBid(bid2).get().getLeadingBidder();
		assertTrue(!bidder1.equals(bidder2));
		assertEquals(lot.getLeadingBidder(), bidder2);
	}

	@Test
	void bidThatEqualsTo_oneIncrMoreThanPrevBid_doesNotbecomePendingAutoBid() {
		Bid bid1 = testBidService.getOneIncrBidAndPlace();
		Lot lot = bid1.getLot();
		Bid bid2 = testBidService.getBidBumpedUpByOneIncrMore(lot, bid1);
		lot.placeBid(bid2);
		ExceptionsCreateor.AutobidNotSet exception = assertThrows(ExceptionsCreateor.AutobidNotSet.class, () -> {
			lot.getPendingAutoBid();
		});
		String expectedExcepId = "3";
		assertEquals(expectedExcepId, exception.getId());
	}

	@Test
	void bidThatIsOver_oneIncrMoreThanPrevBid_becomesPendingAutoBid() {
		Bid bid1 = testBidService.getOneIncrBidAndPlace();
		Lot lot = bid1.getLot();
		Bid bid2 = testBidService.getBidBumpedUpByTwoIncrMore(lot, bid1);// bid2 is bumped up by two increments relative
																			// to bid1
		lot.placeBid(bid2);
		assertTrue(lot.getPendingAutoBid().getAmount() == bid2.getAmount());
	}

	@Test
	void bidThatIsBelow_highestBidIsRefused() {
		Bid bid = testBidService.getOneIncrBidAndPlace();
		ExceptionsCreateor.BidTooLow exception = assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			bid.getLot().placeBid(testBidService.getArbitraryAmountBid(bid.getLot(), -0.01));
		});
		String expectedExcepId = "2";
		assertEquals(exception.getId(), expectedExcepId);
	}

	@Test
	void bidThatIsEqual_highestBidIsRefused() {
		Bid bid = testBidService.getOneIncrBidAndPlace();
		ExceptionsCreateor.BidTooLow exception = assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			bid.getLot().placeBid(testBidService.getArbitraryAmountBid(bid.getLot(), 0.00));
		});
		String expectedExcepId = "2";
		assertEquals(exception.getId(), expectedExcepId);
	}

	@Test
	void bidAgainstSelf_thatIsBelow_highestBidIsRefused() {
		Bid bid = testBidService.getOneIncrBidAndPlace();
		ExceptionsCreateor.BidTooLow exception = assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			bid.getLot().placeBid(testBidService.getArbitraryAmountBid(bid.getLot(), -0.01, bid.getBidder()));
		});
		String expectedExcepId = "2";
		assertEquals(exception.getId(), expectedExcepId);
	}

	@Test
	void bidAgainstSelf_thatIsEqual_highestBidIsRefused() {
		Bid bid = testBidService.getOneIncrBidAndPlace();
		ExceptionsCreateor.BidTooLow exception = assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			bid.getLot().placeBid(testBidService.getArbitraryAmountBid(bid.getLot(), 0.00, bid.getBidder()));
		});
		String expectedExcepId = "2";
		assertEquals(exception.getId(), expectedExcepId);
	}

	@Test
	void bidAgainstSelf_oneIncrMoreThanPrevBid_becomesAutobid_priceUnchanged() {
	    Bid bid1 = testBidService.getOneIncrBidAndPlace();
	    Lot lot = bid1.getLot();
	    double priceBefore = lot.getHighestBid();
	    Bid bid2 = testBidService.getBidBumpedUpByOneIncrMore(lot, bid1, bid1.getBidder());
	    lot.placeBid(bid2);
	    assertEquals(priceBefore, lot.getHighestBid());
	    assertEquals(bid2.getAmount(), lot.getPendingAutoBid().getAmount());
	}

	@Test
	void bidAgainstSelf_twoIncrMoreThanPrevBid_becomesAutobid_priceUnchanged() {
	    Bid bid1 = testBidService.getOneIncrBidAndPlace();
	    Lot lot = bid1.getLot();
	    double priceBefore = lot.getHighestBid();
	    Bid bid2 = testBidService.getBidBumpedUpByTwoIncrMore(lot, bid1, bid1.getBidder());
	    lot.placeBid(bid2);
	    assertEquals(priceBefore, lot.getHighestBid());
	    assertEquals(bid2.getAmount(), lot.getPendingAutoBid().getAmount());
	}

	@Test
	void bidThatIsBelow_highestBid_whenThereExistsAutobid_IsRefused() {
		Bid bid = testBidService.getTwoIncrBidAndPlace();
		assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			bid.getLot().placeBid(testBidService.getArbitraryAmountBid(bid.getLot(), -0.01));
		});

	}

	@Test
	void bidThatIsEqual_highestBid_whenThereExistsAutobid_IsRefused() {
		Bid bid = testBidService.getTwoIncrBidAndPlace();
		assertThrows(ExceptionsCreateor.BidTooLow.class, () -> {
			bid.getLot().placeBid(testBidService.getArbitraryAmountBid(bid.getLot(), 0.00));
		});
	}

	@Test
	void placeBid_thatIsBelowAutoBid_kicksHighestBidUp_byOneIncr_higherThanBid() throws Exception {
		Lot lot = testLotService.getMeSimpleLot();
		Bid autoBid = testBidService.getThreeIncrBid(lot);
		lot.placeBid(autoBid);
		assertEquals(lot.getBiddingIncrement(), lot.getHighestBid());
		assertEquals(autoBid, lot.getPendingAutoBid());

		Bid newBid = testBidService.getOneIncrBid(lot);
		lot.placeBid(newBid);
		assertEquals(testBidService.bumpUpOne(newBid), lot.getHighestBid());
		assertEquals(lot.getLeadingBidder(), autoBid.getBidder());

	}

	@Test
	void bidAgainstSelf_thatIsOverHighestBid_butBelowAutobidThrowsException() throws Exception {
		Bid autoBid = testBidService.getThreeIncrBidAndPlace();
		assertThrows(ExceptionsCreateor.AlreadyLeadingBidder.class, () -> {
			autoBid.getLot()
					.placeBid(testBidService.getArbitraryAmountBid(autoBid.getLot(), ONEINCR, autoBid.getBidder()));
		});

	}

	@Test
	void bidAgainstSelf_thatIsOverHighestBid_andEqualAutobidThrowsException() throws Exception {
		Bid autoBid = testBidService.getThreeIncrBidAndPlace();
		assertThrows(ExceptionsCreateor.AlreadyLeadingBidder.class, () -> {
			autoBid.getLot()
					.placeBid(testBidService.getArbitraryAmountBid(autoBid.getLot(), TWOINCR, autoBid.getBidder()));
		});

	}

	@Test
	void bidAgainstSelf_thatIsOverHighestBid_andOverAutobidThrowsException_isAccepted() {
		Bid autoBid = testBidService.getThreeIncrBidAndPlace();
		autoBid.getLot()
				.placeBid(testBidService.getArbitraryAmountBid(autoBid.getLot(), THREEINCR, autoBid.getBidder()));
		assertEquals(testBidService.bumpUpOne(autoBid), autoBid.getLot().getPendingAutoBid().getAmount());
	}

	@Test
	void placeBid_thatIsEqualToAutoBid_autoBidIsRemoved() throws Exception {
		Lot lot = testLotService.getMeSimpleLot();
		Bid autoBid = testBidService.getThreeIncrBid(lot);
		User autoBidder = lot.placeBid(autoBid).get().getLeadingBidder();

		Bid newBid = testBidService.getTwoIncrBid(lot);
		lot.placeBid(newBid);
		ExceptionsCreateor.AutobidNotSet exception = assertThrows(ExceptionsCreateor.AutobidNotSet.class, () -> {
			lot.getPendingAutoBid();
		});
		String expectedExcepId = "3";
		assertEquals(expectedExcepId, exception.getId());
		assertEquals(autoBid.getAmount(), lot.getHighestBid());
		assertEquals(autoBidder, lot.getLeadingBidder());
	}

	@Test
	void placeBid_thatIsAboveAutoBid_withOnlyOneIncr_leadingBidderChanges_andAutoBidIsRemoved() throws Exception {
		Lot lot = testLotService.getMeSimpleLot();
		Bid autoBid = testBidService.getThreeIncrBid(lot);
		lot.placeBid(autoBid);
		Bid newBid = testBidService.getThreeIncrBid(lot);
		lot.placeBid(newBid);
		assertThat(lot.getHighestBid(), equalTo(testBidService.bumpUpOne(autoBid)));
		assertThat(newBid.getBidder(), equalTo(lot.getLeadingBidder()));

		ExceptionsCreateor.AutobidNotSet exception = assertThrows(ExceptionsCreateor.AutobidNotSet.class, () -> {
			lot.getPendingAutoBid();
		});
		String expectedExcepId = "3";
		assertEquals(expectedExcepId, exception.getId());
	}

	@Test
	void placeBid_thatIsAboveAutoBid_withMoreThanOneIncr_becomesAutoBid() throws Exception {
		Lot lot = testLotService.getMeSimpleLot();
		lot.placeBid(testBidService.getTwoIncrBid(lot));
		Bid newBid = testBidService.getThreeIncrBid(lot);// bids at 20
		assertEquals(testBidService.bumpOneDown(newBid), lot.placeBid(newBid).get().getHighestBid()); // new highest bid
																										// is only
																										// raised to one
																										// incrementA
		assertEquals(lot.getLeadingBidder(), newBid.getBidder());
		assertEquals(newBid, lot.getPendingAutoBid());

	}
	
	@Test
	@Tag("reserve")
	void getWinner_isEmpty_whileAuctionIsRunning() {
	    Lot lot = lotWithReserve(0.0);
	    lot.placeBid(testBidService.getArbitraryAmountBid(lot, 20.0));
	    assertTrue(lot.getWinner().isEmpty());
	}

	@Test
	@Tag("reserve")
	void getWinner_isEmpty_whenNobodyBid() throws IllegalAccessException {
	    Lot lot = lotWithReserve(0.0);
	    moveClockPastEnd(lot);
	    assertTrue(lot.getWinner().isEmpty());
	}

	@Test
	@Tag("reserve")
	void leader_wins_atTheCurrentPrice_whenThereIsNoReserve() throws IllegalAccessException {
	    Lot lot = lotWithReserve(0.0);
	    Bid bid = testBidService.getArbitraryAmountBid(lot, 20.0);
	    lot.placeBid(bid);                                      // price £5, secret max £20
	    moveClockPastEnd(lot);
	    assertEquals(bid.getBidder(), lot.getWinner().get());
	    assertEquals(5.0, lot.getSalePrice().get());
	}

	@Test
	@Tag("reserve")
	void nobody_wins_whenLeadersMaximum_isBelowReserve() throws IllegalAccessException {
	    Lot lot = lotWithReserve(50.0);
	    lot.placeBid(testBidService.getArbitraryAmountBid(lot, 20.0));   // max £20 < reserve £50
	    moveClockPastEnd(lot);
	    assertTrue(lot.getWinner().isEmpty());
	    assertTrue(lot.getSalePrice().isEmpty());
	}

	@Test
	@Tag("reserve")
	void leader_wins_andPaysReserve_whenMaximumCoversReserve() throws IllegalAccessException {
	    Lot lot = lotWithReserve(50.0);
	    Bid bid = testBidService.getArbitraryAmountBid(lot, 100.0);
	    lot.placeBid(bid);                                      // price £5, secret max £100
	    moveClockPastEnd(lot);
	    assertEquals(bid.getBidder(), lot.getWinner().get());
	    assertEquals(50.0, lot.getSalePrice().get());           // pays the reserve, not £5
	}

	@Test
	@Tag("reserve")
	void leader_paysCurrentPrice_whenItIsAlreadyAboveReserve() throws IllegalAccessException {
	    Lot lot = lotWithReserve(50.0);
	    lot.placeBid(testBidService.getArbitraryAmountBid(lot, 60.0));   // A: price £5, max £60
	    Bid bidB = testBidService.getArbitraryAmountBid(lot, 80.0);
	    lot.placeBid(bidB);                                              // B: price £65, max £80
	    moveClockPastEnd(lot);
	    assertEquals(bidB.getBidder(), lot.getWinner().get());
	    assertEquals(65.0, lot.getSalePrice().get());
	}

	@Test
	void addingLotsFromManyThreadsAtOnce_losesNone() throws Exception {
	    User user = testUserService.getMeSimpleUser();
	    int threads = 8;
	    int lotsPerThread = 1_000;

	    // ARRANGE: build every lot first, one list per thread
	    List<List<Lot>> lotsForEachThread = new ArrayList<>();
	    for (int t = 0; t < threads; t++) {
	        List<Lot> lots = new ArrayList<>();
	        for (int i = 0; i < lotsPerThread; i++)
	            lots.add(testLotService.getMeSimpleLot());
	        lotsForEachThread.add(lots);
	    }

	    // ACT: all threads wait at the latch, then add their lots together
	    ExecutorService pool = Executors.newFixedThreadPool(threads);
	    CountDownLatch startSignal = new CountDownLatch(1);
	    List<Future<?>> results = new ArrayList<>();
	    for (List<Lot> lots : lotsForEachThread) {
	        results.add(pool.submit(() -> {
	            startSignal.await();
	            for (Lot lot : lots)
	                user.addLotToSet(lot);
	            return null;
	        }));
	    }
	    startSignal.countDown();
	    try {
	        for (Future<?> f : results)
	            f.get(10, TimeUnit.SECONDS);
	    } finally {
	        pool.shutdownNow();
	    }

	    // ASSERT: nothing was lost
	    assertEquals(threads * lotsPerThread, user.getNumberOfLots());
	}

}
