/**
 * 
 */
package com.project.biddingSoft.domain;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import javax.annotation.PostConstruct;
import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.DiscriminatorValue;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.OneToMany;
import javax.persistence.OneToOne;
import javax.persistence.PrimaryKeyJoinColumn;
import javax.persistence.Transient;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.project.biddingSoft.service.ExceptionsCreateor;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * @author nuchem
 *
 */
@Entity
@Component
@DiscriminatorValue("Lot")
@PrimaryKeyJoinColumn(name = "id")
@ToString(callSuper = true, includeFieldNames = true)
@Setter
@Getter
public class Lot extends Storable {

	@Transient
	@JsonIgnore
	public static final String ANSI_RED = "\u001B[31m";
	@Transient
	@JsonIgnore
	public static final String ANSI_RESET = "\u001B[0m";
	@Transient
	@JsonIgnore
	private static final Logger logger = LoggerFactory.getLogger(Lot.class);
	@Getter
	@Autowired
	@Transient
	public static ExceptionsCreateor bidSoftExcepFactory;

	@Autowired
	@Qualifier("BiddingSoftExceptionsFactory")
	public void setBidSoftExcepFactory(ExceptionsCreateor bidSoftExcepFactory) {
		Lot.bidSoftExcepFactory = bidSoftExcepFactory;
	}

	@JsonManagedReference(value = "bidOnLot")
	@JsonProperty("bidSet")
	@OneToMany(fetch = FetchType.LAZY, mappedBy = "lot", cascade = CascadeType.ALL) // variable in Bid class - that
																					// links bid to its lot
	private Set<Bid> bidSet = Collections.synchronizedSet(new HashSet<Bid>());

	@ToString.Exclude
	@JsonBackReference(value = "lotOnUser")
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id", referencedColumnName = "id", nullable = false)
	@JsonProperty("user")
	private User user;

	@JsonProperty("startingPrice")
	@Value("${Lot.startingPrice}")
	private double startingPrice;

	@Value("${Lot.biddingIncrement}")
	@JsonProperty("biddingIncrement")
	private double biddingIncrement;
	@Setter(AccessLevel.NONE)
	@Column(nullable = true)
	private double highestBid;   // 0 until the first bid
	@Value("${Lot.title}")
	@JsonProperty("title")
	public String title;

	@JsonProperty("description")
	@Value("${Lot.description}")
	private String description;
	@Transient
	@Value("${Lot.timeZone}")
	@JsonProperty("ZONE")
	private ZoneId ZONE;

	@JsonProperty("reservePrice")
	@Value("${Lot.reservePrice}")
	@Column(nullable = true)
	private double reservePrice;

	@JsonProperty("startTime")
	@Column(nullable = false)
	private Instant startTime = Instant.now();
	@JsonProperty("endTime")
	@Column(nullable = false)
	private Instant endTime = Instant.now().plus(Duration.ofDays(1));

	@JsonIgnoreProperties(value = { "applications", "hibernateLazyInitializer" })
	@OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
	@JoinColumn(name = "leadingBidder_userId", referencedColumnName = "id")
	@JsonProperty("leadingBidder")
	@Setter(AccessLevel.NONE)
	private User leadingBidder;

	@ToString.Exclude
	@OneToOne(cascade = CascadeType.ALL, fetch = FetchType.LAZY, orphanRemoval = true)
	@JoinColumn(name = "autoBid_id")
	@JsonProperty("pendingAutoBid")
	@Setter(AccessLevel.NONE)
	private Bid pendingAutoBid;

	@Value("#{T(java.time.Duration).parse('${Lot.triggerDuration}')}")
	private Duration triggerDuration;
	@Value("#{T(java.time.Duration).parse('${Lot.autoExtendDuration}')}")
	private Duration autoExtendDuration;
	@Setter(AccessLevel.NONE)
	private Instant extendedEndtime = endTime;

	@Setter(AccessLevel.NONE)
	@Getter(AccessLevel.NONE)
	@Transient
	private Clock clock;

	// Constructors
	@JsonCreator
	public Lot() {

	}

	public Lot(LotBuilder lotBuilder) {
		this.user = lotBuilder.user;
		this.bidSet = lotBuilder.bidSet;
		this.title = lotBuilder.title;
		this.description = lotBuilder.description;
		this.startingPrice = lotBuilder.startingPrice;
		this.reservePrice = lotBuilder.reservePrice;
		this.biddingIncrement = lotBuilder.biddingIncrement;
		this.triggerDuration = lotBuilder.triggerDuration;
		this.autoExtendDuration = lotBuilder.autoExtendDuration;
		this.ZONE = lotBuilder.ZONE;
		clock = Clock.system(this.ZONE);
		this.startTime = lotBuilder.startTime;
		this.endTime = lotBuilder.endTime;
		this.extendedEndtime = lotBuilder.extendedEndtime;
		user.addLotToSet(this);
	}

	@PostConstruct // is only called after default constructor
	public void postConstruct() {
		clock = Clock.system(ZONE);

	}

	public Optional<Lot> placeBid(Bid bid) {
		Objects.requireNonNull(bid);
		bid.setAmount((((int) (bid.getAmount() / biddingIncrement)) * biddingIncrement));// in a real application we'd
		// want to relate back to
		// the bidder the modified
		// amount
		if (bid.getBidder().equals(this.user))
			throw bidSoftExcepFactory.new BidderOwnsLot();
		// if bidder bids against themselves and bid amount is higher than highestBid
		// and lower than pendingAutoBid (if there's one)
		else if (leadingBidder != null && leadingBidder.equals(bid.getBidder()) && (bid.getAmount() > highestBid
				&& (pendingAutoBid != null && bid.getAmount() <= pendingAutoBid.getAmount())))
			throw bidSoftExcepFactory.new AlreadyLeadingBidder();


		// takes care of checking the timings, assuring bid is higher or equal to at
		// least one biddingIncrement,
		// and startingPrice (if there is one), and adding bid to bidList.
		addBid(bid);

		if (pendingAutoBid == null) {
			if (leadingBidder != null && leadingBidder.equals(bid.getBidder())) {
				pendingAutoBid = bid; // leader raising their own max: price unchanged
			} else {
				if (highestBid == 0.0 && startingPrice > 0.0)
					highestBid = startingPrice; // first bid on a lot with a starting price
				else
					highestBid += biddingIncrement;
				if (bid.getAmount() > highestBid) // bid more than one increment above: becomes the auto-bid
					pendingAutoBid = bid;
				leadingBidder = bid.getBidder();
			}
		} else {// there's already an pendingAutoBid in place
			if (bid.getAmount() < pendingAutoBid.getAmount())
				highestBid = bid.getAmount() + biddingIncrement;
			else if (bid.getAmount() == pendingAutoBid.getAmount()) {
				highestBid = pendingAutoBid.getAmount();
				pendingAutoBid = null;
				logger.info(ANSI_RED + "Your bid was accepted but equals an existing autobid" + ANSI_RESET);

			} else {// bid amount is higher than pendingAutoBid
				if (leadingBidder.equals(bid.getBidder()))
					logger.info(ANSI_RED + "Your increased pending auto bid has been accepted" + ANSI_RESET);
				else
					highestBid = pendingAutoBid.getAmount() + biddingIncrement;
				leadingBidder = bid.getBidder();
				if (bid.getAmount() <= highestBid)
					pendingAutoBid = null;
				else
					pendingAutoBid = bid;

			}
		}

		return Optional.of(this);// in order to allow one to use placeBid() in a 'chained' fashion

	}

	@JsonIgnore
	public Optional<User> getWinner() {
	    if (!hasLotExpired(Instant.now(clock)) || leadingBidder == null)
	        return Optional.empty();
	    if (leadersMaximum() < reservePrice)
	        return Optional.empty();
	    return Optional.of(leadingBidder);
	}

	@JsonIgnore
	public Optional<Double> getSalePrice() {
	    if (getWinner().isEmpty())
	        return Optional.empty();
	    return Optional.of(Math.max(highestBid, reservePrice));
	}

	private double leadersMaximum() {
	    return pendingAutoBid != null ? pendingAutoBid.getAmount() : highestBid;
	}
	
	private void addBid(Bid bid) {
		Instant now = Instant.now(clock);
		if (!hasLotStarted(now))
			throw bidSoftExcepFactory.new LotHasNotStartedException();

		checkBidHighEnough(bid);

		if (!hasLotExpired(now))
			bidSet.add(bid);
		else
			throw bidSoftExcepFactory.new LotHasEndedException();

		if (isInTriggerPeriod(now))
			extendedEndtime = extendedEndtime.plus(autoExtendDuration);
	}

	private boolean isInTriggerPeriod(Instant now) {
		return now.compareTo(extendedEndtime) < 0 && now.compareTo(extendedEndtime.minus(triggerDuration)) >= 0;
	}

	private boolean hasLotExpired(Instant now) {
		return now.compareTo(extendedEndtime) >= 0;
	}
	
	private boolean hasLotStarted(Instant now) {
	    return now.compareTo(startTime) >= 0;
	}

	private void checkBidHighEnough(Bid bid) {
		boolean isHihger = false;
		if (highestBid > 0.0)// there are bid/s already placed
			isHihger = bid.getAmount() >= highestBid + biddingIncrement;
		else {// no bids placed yet
				// there's startingPrice and bid is less OR there's isn't startingPrice and bid
				// is lower than 1 increment
			if (startingPrice > 0.0 && bid.getAmount() < (startingPrice))
				throw bidSoftExcepFactory.new BidTooLow(startingPrice);
			else if (startingPrice == 0.0 && (bid.getAmount() < biddingIncrement))
				throw bidSoftExcepFactory.new BidTooLow(bid.getAmount(), biddingIncrement);
			else
				isHihger = true;

		}
		if (!isHihger)
			throw bidSoftExcepFactory.new BidTooLow(bid.getAmount(), highestBid, biddingIncrement);

	}

	@JsonIgnore
	public Bid getPendingAutoBid() {
		if (pendingAutoBid != null)
			return pendingAutoBid;
		else
			throw bidSoftExcepFactory.new AutobidNotSet();
	}

	/**
	 * @param index
	 * @return the bid found at the position of index in the iterator based on the
	 *         set
	 */
	public Bid getBid(int index) {
		Iterator<Bid> iter = bidSet.iterator();
		Bid bid = null;
		for (int i = 0; iter.hasNext(); i++) {
			bid = iter.next();
			if (i == index)
				return bid;
		}
		throw new IndexOutOfBoundsException();
	}

	public boolean contains(Bid bid) {
		return bidSet.contains(bid);
	}

	public User getUser() {
		return user;
	}

	public void setUser(User user) {
		this.user = user;
	}

	public final static class LotBuilder {

		private ZoneId ZONE;
		private User user;
		private String title;
		private String description;
		private double startingPrice;
		private double biddingIncrement;
		private double reservePrice;
		private Duration triggerDuration;
		private Duration autoExtendDuration;
		private Instant extendedEndtime;
		private Set<Bid> bidSet;
		private Instant endTime;
		private Instant startTime = Instant.now();
		
		public LotBuilder description(String description) {
			this.description = description;
			return this;
		}

		public LotBuilder timeZone(ZoneId ZONE) {
			this.ZONE = ZONE;
			return this;
		}

		public LotBuilder(Set<Bid> bidSet) {
			this.bidSet = Collections.synchronizedSet(new HashSet<Bid>(bidSet));
		}

		public LotBuilder reservePrice(double reservePrice) {
			this.reservePrice = reservePrice;
			return this;
		}
		
		public LotBuilder startTime(Instant startTime) {
		    this.startTime = startTime;
		    return this;
		}
		
		public LotBuilder endTime(Instant endTime) {
			this.endTime = endTime;
			this.extendedEndtime = this.endTime;
			return this;
		}

		public LotBuilder triggerDuration(Duration triggerDuration) {
			this.triggerDuration = triggerDuration;
			return this;
		}

		public LotBuilder autoExtendDuration(Duration autoExtendDuration) {
			this.autoExtendDuration = autoExtendDuration;
			return this;
		}

		public Lot build() {
			return new Lot(this);
		}

		public LotBuilder user(User user) {
			this.user = user;
			return this;
		}

		public LotBuilder title(String title) {
			this.title = title;
			return this;
		}

		public LotBuilder startingPrice(double startingPrice) {
			this.startingPrice = startingPrice;
			return this;
		}

		public LotBuilder biddingIncrement(double biddingIncrement) {
			this.biddingIncrement = biddingIncrement;
			return this;
		}

	}


}
