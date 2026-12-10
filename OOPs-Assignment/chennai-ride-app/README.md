# Chennai Ride App — OOPs Assignment (Core Java 17)

Core Java 17 in-memory ride-hailing simulation engine for Chennai supporting **Bike**, **Auto**, **Cab Economy**, and **Cab Premium** rides, surge & itemized fare receipts, captain matching, OTP trip lifecycle, polymorphic payments (`UPI`, `Cash`, `Wallet`), notifications, ratings, and balanced end-of-day earnings reconciliation.

## 1. How to Compile and Run

### Windows (`build.bat`)
```bat
cd OOPs-Assignment\chennai-ride-app
build.bat
```

### Linux / macOS / Git Bash (`build.sh`)
```bash
cd OOPs-Assignment/chennai-ride-app
chmod +x build.sh
./build.sh
```

### Direct `javac --release 17` / `java` Commands
```powershell
javac -encoding UTF-8 --release 17 -d out (Get-ChildItem src -Recurse -Filter *.java | ForEach-Object FullName)
java -Dfile.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp
```

- Run the automated check suite standalone:
  ```bash
  java -Dfile.encoding=UTF-8 -cp out com.ridehailing.check.SelfCheck
  ```
- Run the **Bonus Interactive Console Menu** (Customer, Captain, Operations Dashboard, Simulated Clock):
  ```bash
  java -Dfile.encoding=UTF-8 -cp out com.ridehailing.app.ChennaiRideApp --menu
  ```

## 2. OOPs Concept Mapping

| OOPs Concept | Where Used (Class & Members) |
|---|---|
| **Encapsulation** | `private` fields across all classes; `Ride` exposes **no `setStatus()`** and no public setters — state transitions occur only via `assignCaptain()`, `markArrived()`, `start()`, `changeDestination()`, `endEarly()`, `reachDestination()`, `markPaymentPending()`, `complete()`, `cancel()` |
| **Abstraction (abstract class)** | `User` (`getRole()`), `Vehicle` (`getType()`, `baseFare()`, `perKmRate()`, `perMinuteRate()`, `minimumFare()`, `seatCapacity()`, `averageSpeedKmph()`, `peakSpeedKmph()`), and `Cab` (`luggageCapacity()`) |
| **Abstraction (interface)** | `Payable` (`pay()`, `method()`, `status()`, `resultMessage()`) and `Notifier` (`notify()`, `default handles()`) |
| **Hierarchical inheritance** | `User -> Customer / Captain`; `Vehicle -> Bike / Auto / Cab` |
| **Multilevel inheritance** | `Vehicle -> Cab -> CabEconomy / CabPremium` (`Cab.toString()` reuses `super.toString()`, `CabPremium` overrides `averageSpeedKmph()`) |
| **Runtime polymorphism** | Single `final calculateBaseFare(double, long)` method in `Vehicle` invokes subclass-overridden `baseFare()`, `perKmRate()`, `perMinuteRate()`, and `minimumFare()` |
| **Dynamic dispatch** | `PaymentService.processPayment()` calls `payable.pay(total)` without `instanceof`; `RideService.notifyAllHandlers()` iterates `List<Notifier>` seamlessly (including `WhatsAppNotifier` without altering `RideService`) |
| **Method overloading** | Overloaded constructors chained with `this(...)` in `User`, `Customer`, `Captain` (3 constructors), and `Vehicle`; overloaded `bookRide(...)` in `RideService` and `calculateSurge(...)` in `FareService` |
| **Composition** | `Captain` holds a `private final Vehicle` set once in the constructor (cannot exist without a vehicle) |
| **Aggregation** | `Ride` references independent `Customer` and `Captain` instances |
| **Immutability / value objects** | `final` immutable `Money`, `Location`, `FareEstimate`, `FareReceipt` (computes its own subtotal/GST/total), `TimelineEntry`, `OutstandingFee`, and `RideRequest` |
| **Enums with fields & methods** | `VehicleType` (`seats`, fees, `canCarry()`), `RideStatus` (`label`, `active`, `canBeCancelled()`), `CaptainStatus` (`canReceiveOffers()`), `PaymentMethod`, `CancellationReason` (with nested `Party` enum and `isAllowedFor()`) |
| **`static` members** | Sequential ID counters (`Customer.nextCustomerSeq`, `Captain.nextCaptainSeq`, `Ride.nextRideSeq`), `FareReceipt.GST_PERCENT`, `FareReceipt.NIGHT_SURCHARGE_PERCENT`, `EarningsService.COMMISSION_PERCENT`, `ChennaiPlaces` constants, `Money.ZERO` |
| **`final` keyword** | `final` classes (`Money`, `Location`, `Bike`, `Auto`, `CabEconomy`, `CabPremium`, `Ride`, `FareReceipt`, `DayEarnings`), `final` `Vehicle.calculateBaseFare()`, `final` `equals`/`hashCode` in `User`, `Vehicle`, `Ride`, `final` fields throughout |
| **`equals()` / `hashCode()` / `toString()`** | Identity equality by ID in `User` and `Ride`, by `registrationNumber` in `Vehicle`, coordinate equality in `Location`, numeric value equality in `Money` |
| **Custom exceptions** | Checked `RideHailingException` hierarchy (`InvalidBookingException`, `OutOfServiceAreaException`, `ActiveRideExistsException`, `PaymentPendingException`, `NoCaptainAvailableException`, `CaptainNotEligibleException`, `CaptainBusyException`, `InvalidRideStatusException`, `InvalidOtpException`, `InsufficientWalletBalanceException`) |

## 3. Exception Handling Strategy: Checked vs. Unchecked

- **Checked exceptions (`RideHailingException` and subclasses):** Used for recoverable **business and workflow outcomes** that callers must handle cleanly (such as out-of-service pickup/drop, active ride conflict, pending payment block, no captain available, OTP mismatch, insufficient wallet balance, or illegal ride state transitions).
- **Unchecked exceptions (`IllegalArgumentException`, `IllegalStateException`):** Used for **programming or contract bugs** (negative `Money` arithmetic, invalid Tamil Nadu number plate, invalid phone number, null location, non-customer asking for OTP, or reusing a single-use `Payable` object).
- All simulated day scenarios catch checked exceptions cleanly and print readable domain messages without crashing with stack traces.

## 4. Class Architecture Diagram (Bonus)

```mermaid
classDiagram
    class User {
        <<abstract>>
        -String id
        -String name
        -Location location
        +getRole()* String
        #moveTo(Location)
        +receiveRating(int)
    }
    class Customer {
        -String upiId
        -Money walletBalance
        +topUpWallet(Money)
        +debitWallet(Money)
    }
    class Captain {
        -Vehicle vehicle
        -CaptainStatus status
        -Money duesOwed
        +verifyKyc()
        +goOnline(Location, LocalDateTime)
        +acceptRide(String, LocalDateTime)
    }
    class Vehicle {
        <<abstract>>
        -String registrationNumber
        +calculateBaseFare(double, long) Money
        +travelMinutes(double, boolean, boolean) long
    }
    class Cab {
        <<abstract>>
        +luggageCapacity()* int
        +hasAirConditioning() boolean
    }
    class Payable {
        <<interface>>
        +pay(Money) PaymentStatus
    }
    class Notifier {
        <<interface>>
        +notify(User, RideEvent, String)
        +handles(RideEvent) boolean
    }
    User <|-- Customer
    User <|-- Captain
    Captain *-- Vehicle : composition
    Vehicle <|-- Bike
    Vehicle <|-- Auto
    Vehicle <|-- Cab
    Cab <|-- CabEconomy
    Cab <|-- CabPremium
    Ride o-- Customer : aggregation
    Ride o-- Captain : aggregation
    Payable <|.. UpiPayment
    Payable <|.. CashPayment
    Payable <|.. WalletPayment
    Notifier <|.. PushNotifier
    Notifier <|.. SmsNotifier
    Notifier <|.. WhatsAppNotifier
```
