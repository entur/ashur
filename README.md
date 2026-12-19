# Ashur

Ashur performs a filtering and normalization job of NeTEx datasets, using a set of API's and rules currently defined in the [netex-tools](https://github.com/entur/netex-tools) repository.

Contents:
- [Filtering profiles](#filtering-profiles)
- [What the standard profile changes](#what-the-standard-profile-changes)
- [What consumers should know](#what-consumers-should-know)
- [Filtering report](#filtering-report)
- [Messaging contract](#messaging-contract)
- [Development](#development)

## Filtering profiles

A filtering request names one of three profiles.

### `StandardImportFilter`: the public export

Requested by Marduk for every delivery and for every nightly run. Its output, after validation, is the dataset published on the Open Data Portal. It applies all the rules of [What the standard profile changes](#what-the-standard-profile-changes).

### `IncludeBlocksAndRestrictedJourneysFilter`: the private export

Requested by Marduk, in addition to the standard profile, for providers that have the export of vehicle blocks enabled. The result is stored in a private bucket and served to the provider through the timetable API. It is never copied to the public folders.

It applies the same rules as the standard profile, with these differences:
- objects that are not public are kept (the [non-public data](#non-public-data) rule does not apply);
- the `VehicleScheduleFrame` is kept;
- a `Block` is kept only if it refers to at least one `ServiceJourney` and one `DayType` that are themselves kept. When no `Block` remains, the `VehicleScheduleFrame` is removed.

### `AsIsImportFilter`: no filtering

Applies none of the rules below: nothing is removed, nothing is rewritten, XML comments and file names are kept. The files are still parsed and written again, so their formatting can differ from the delivery. Marduk does not request this profile; it exists for testing and for possible future use.

## What the standard profile changes

Unless stated otherwise, the rules apply to both the standard and the private profile.

Rules that name a path apply to frames placed directly under `PublicationDelivery/dataObjects` and to frames placed in a `CompositeFrame`, unless the path given is specific to `CompositeFrame`.

### Publication window

The publication window runs from **2 days before** the day of the filtering run to **3 years after** it (dates in the Europe/Oslo time zone).

| Object | Rule |
|---|---|
| `ServiceJourney` | Removed when it has no operating day in the window. A journey with no calendar at all (no `DayTypeRef` and no `DatedServiceJourney`) is removed. |
| `DatedServiceJourney` | Removed when its `ServiceJourney` is removed, or when its `OperatingDay` is outside the window. |
| `DayTypeRef` in a kept `ServiceJourney` | Removed when that `DayType` has no date in the window. A journey can therefore keep fewer `DayTypeRef`s than it was delivered with. |
| `DayTypeAssignment` | Removed when it does not contribute a date in the window to a kept journey. |
| `OperatingPeriod`, `OperatingDay` | Removed when no kept journey uses them inside the window. A kept `OperatingPeriod` is written unchanged: its bounds are not cut to the window. An `OperatingDay` that bounds a kept `OperatingPeriod` is kept even when it lies outside the window. |

How the operating days of a `ServiceJourney` are computed:

- For each `DayTypeRef` of the journey, the `DayTypeAssignment`s of that `DayType` are read. An assignment gives a single date (`Date`), a reference to an `OperatingDay` (its `CalendarDate`), or a reference to an `OperatingPeriod`.
- Each bound of an `OperatingPeriod` is read either as a literal date (`FromDate` / `ToDate`) or as a reference to an `OperatingDay` (`FromOperatingDayRef` / `ToOperatingDayRef`), and the two bounds may use different forms. A period with an unresolved bound contributes no day.
- A period is restricted to the `DaysOfWeek` of the `DayType`, when the `DayType` has any.
- An assignment with `isAvailable` set to `false` removes its date, operating day or period from the days of that `DayType`. A period whose days in the window are all removed this way does not count.
- A `DatedServiceJourney` adds its `OperatingDay` to the days of the `ServiceJourney` it refers to.
- The last `ArrivalDayOffset` of the journey is taken into account at the start of the window: a journey that starts before the window and arrives inside it is kept. An operating day `D` is in the window when `D` + offset is not before the start of the window and `D` is not after its end.

### Non-public data

Standard profile only. Every object that has an `id` and a `publication` attribute with a value other than `public` is removed, together with everything it contains. An object without the attribute is public. In practice this removes the objects marked `publication="restricted"`.

### Elements never written

| Element | Path |
|---|---|
| `VehicleScheduleFrame` (standard profile only) | the frame and all its content, including `Block`s |
| `SiteFrame` | the frame and all its content |
| `DeadRun` | `TimetableFrame/vehicleJourneys/DeadRun` |
| `trainNumbers` | `TimetableFrame/trainNumbers` |
| `serviceFacilitySets` | `TimetableFrame/serviceFacilitySets` |
| `ServiceJourney/parts` | `TimetableFrame/vehicleJourneys/ServiceJourney/parts` |
| `dataSources` | `ResourceFrame/dataSources` |
| `ContactDetails/Email` of operators and authorities | `ResourceFrame/organisations/Operator/ContactDetails/Email`, `ResourceFrame/organisations/Authority/ContactDetails/Email` |
| `Line/routes` | `ServiceFrame/lines/Line/routes` |
| `Codespace/Description` | `CompositeFrame/codespaces/Codespace/Description` |
| XML comments | everywhere |

### Pruning

Once the rules above have removed objects, Ashur removes what they leave behind, and repeats until nothing more changes.

| What | Rule |
|---|---|
| Unreferenced objects | An object of one of these types is removed when no kept object refers to it: `Line`, `Route`, `RoutePoint`, `JourneyPattern`, `ServiceLink`, `ScheduledStopPoint`, `DestinationDisplay`, `Notice`, `Operator`, `DayType`, `OperatingPeriod`, `OperatingDay`. |
| `ScheduledStopPoint` and `PassengerStopAssignment` | A `ScheduledStopPoint` that only a `PassengerStopAssignment` refers to is removed, and that `PassengerStopAssignment` with it. |
| `ServiceJourneyInterchange` | Removed unless both its `FromJourneyRef` and its `ToJourneyRef` refer to a `ServiceJourney` that is kept. |
| `NoticeAssignment` | Removed when it is left without a `NoticeRef` or without a `NoticedObjectRef`. |
| Contained objects | An object contained in a removed object is removed. |
| References | A reference (an element with a `ref` attribute) is removed when the object it points to is not among the kept objects of the dataset. See the exception below. |
| Empty collections | A collection element (`lines`, `routes`, `notices`, `dayTypes`, ...) left empty is replaced by an XML comment saying that it was removed. |
| Line files | A line file in which no `ServiceJourney` or `DatedServiceJourney` remains is removed from the archive. |

References of the following types are never removed, because they point to objects that live outside the dataset:

| Reference | Points to |
|---|---|
| `QuayRef` | the stop place register |
| `VehicleTypeRef`, `TrainElementRef`, `TractiveElementTypeRef`, `TrailingElementTypeRef` | vehicle and train element types kept in an external register |

Any other reference to an object that is not part of the delivered dataset is removed.

### Rewritten elements

| Element | What Ashur writes |
|---|---|
| `PublicationDelivery` namespaces | The namespace declarations are replaced by a fixed set: the NeTEx namespace as default, `gis` (GML) and `siri`. |
| `PublicationDelivery/@xsi:schemaLocation` | Removed. |
| `PublicationDelivery/@version` | Kept as delivered. Only when the attribute is absent, `1.15:NO-NeTEx-networktimetable:1.5` is written. |
| `CompositeFrame/@created` | Set to the time the delivery was received. |
| `CompositeFrame/FrameDefaults` | Replaced by a `FrameDefaults` holding only a `DefaultLocale` with `TimeZone` `Europe/Oslo` and `DefaultLanguage` `no`. |
| `CompositeFrame/validityConditions/ValidBetween` | Written as an `AvailabilityCondition` with a generated id (`<CODESPACE>:AvailabilityCondition:<n>`) and `version="1"`. Its `FromDate` and `ToDate` are set to the start and the end of the publication window. |
| `CompositeFrame/validityConditions/AvailabilityCondition` | Its `FromDate` is set to the start of the publication window. |
| `ServiceCalendar` in a `ServiceCalendarFrame` | The `ServiceCalendar` element and its `FromDate` and `ToDate` are not written. Its content (`dayTypes`, `operatingDays`, `operatingPeriods`, `dayTypeAssignments`) is written directly in the `ServiceCalendarFrame`. |
| `PassengerStopAssignment/QuayRef` | All attributes other than `ref` are removed (`version`, for example). |
| `JourneyPattern` without a `Name` | Gets the `Name` of the `Route` it refers to, when that route has one. |

The files are written again from the parsed XML: indentation, line breaks and the form of empty elements are not preserved.

### File names

Every file of the archive is renamed.

| File | Name |
|---|---|
| Shared file (name starting with `_`) | `_<CODESPACE>_shared_data.xml` |
| Line file, line with a `PublicCode` | `<CODESPACE>_<CODESPACE>-<Line or FlexibleLine>-<PrivateCode, or PublicCode when absent>_<PublicCode>_<Name>.xml` |
| Line file, line without a `PublicCode` | `<CODESPACE>_<id of the line>_<Name>.xml` |

Example: `ATB_ATB-Line-25_25_Vikasen---Singsaker.xml`.

The parts taken from the data are made safe for a file name: Nordic and accented letters are transliterated (`å` to `a`, `ø` to `o`, `æ` to `e`, `ö` to `o`, `é` to `e`, ...), any other non-ASCII character is dropped, and white space and the characters `' . / \ : < > " | ? * ;` become `-`. When two files would get the same name, the second one gets the suffix `_2`, the third `_3`, and so on.

## What consumers should know

- **A published file changes without a new delivery.** The publication window moves forward every day, and Marduk runs the last delivery of each codespace through the pipeline again every night. Journeys that have left the window disappear from the published file, and with them the lines, stop points, notices and calendar objects that only they used.
- **Several NeTEx versions are published side by side**, because each dataset keeps the version its provider declared.
- **Line files can disappear**, when a line has no journey left in the window.
- **Generated ids are not stable.** The id of the `AvailabilityCondition` that replaces a `ValidBetween` comes from a counter and changes from one run to the next.
- **The flexible transport dataset does not go through Ashur.** Marduk adds its files to the archive after the filtering. Their content, including journeys in the past, is published as received, and their file names are not changed.
- **A dataset without any journey in the window is not published.** The filtering fails (see below) and the previous publication of the codespace stays in place.

## Filtering report

Ashur sends a status message when a run starts and when it ends. The final message (`SUCCESS` or `FAILED`) carries a JSON report as its body. The same report is stored in the Ashur bucket.

```json
{
  "created": "2026-12-18T02:14:07.123",
  "correlationId": "5f0c1c5e-...",
  "codespace": "rb_atb",
  "filterProfile": "StandardImportFilter",
  "status": "SUCCESS",
  "reason": null,
  "entityTypeCounts": {
    "Line": 78,
    "ServiceJourney": 15234,
    "DayType": 412
  }
}
```

| Field | Content |
|---|---|
| `filterProfile` | The profile that was applied. |
| `status` | `SUCCESS` or `FAILED`. |
| `reason` | A text for failures that have no error code; otherwise `null`. |
| `entityTypeCounts` | Number of objects written to the filtered dataset, per element name. Absent when the run failed. |

Status values:

| Status | Meaning |
|---|---|
| `STARTED` | Ashur has begun to process the request. |
| `SUCCESS` | The filtered dataset has been uploaded. The message gives its path. |
| `FAILED` | The run failed. The error code `NO_JOURNEYS_IN_NETEX_DATASET` is given when no `ServiceJourney` or `DatedServiceJourney` remains after filtering. Any other failure is reported with the reason `Unexpected system error`. |

Marduk checks the report before it continues: the profile in the report must be the one it requested, and the report of a standard run must not count any `Block`. A dataset that fails this check is not published.

## Messaging contract

Ashur communicates over Google PubSub and Google Cloud Storage.

**Request.** Ashur reads the subscription `FilterNetexFileQueue` (in the Ashur project, on the topic of the same name in the Marduk project). A request has no body; its attributes are:

| Attribute | Content |
|---|---|
| `RutebankenTargetFileHandle` | Path of the zip archive to filter, in the Marduk exchange bucket. Required. |
| `EnturDatasetReferential` | Codespace of the dataset, for example `rb_atb`. Required. |
| `EnturFilteringProfile` | One of the three [profiles](#filtering-profiles). Required. |
| `RutebankenCorrelationId` | Correlation id of the import. One import uses the same id for both profiles. |
| `FileCreatedTimestamp` | When the delivery was received (ISO local date-time). Written to `CompositeFrame/@created`. Optional. |
| `NetexSource` | Name of the requesting system. Informational. |

**Status.** Ashur publishes to the topic `FilterNetexFileStatusQueue` in the Marduk project. The attributes of the request are repeated, with these additions:

| Attribute | Content |
|---|---|
| `Status` | `STARTED`, `SUCCESS` or `FAILED`. |
| `FilteredNetexFilePath` | On success: path of the filtered archive in the Ashur exchange bucket. |
| `FilteringErrorCode` | On failure: the error code, when there is one. |
| `FilteringFailureReason` | On failure: the reason, when there is no error code. |

The body of a `SUCCESS` or `FAILED` message is the [filtering report](#filtering-report).

**Buckets.**

| Bucket | Use |
|---|---|
| Marduk exchange bucket (`marduk-exchange-<env>`) | Read: the archive to filter. |
| Ashur internal bucket (`ror-ashur-internal-gcp-<env>`) | Written: the filtered archive at `<codespace>/<correlationId>/<profile>/filtered_<name of the input file>`, the report at `reports/<codespace>/filtering-report-<correlationId>.json`, and the claims of the redelivery guard under `claims/`. |
| Ashur exchange bucket (`ror-ashur-exchange-gcp-<env>`) | Written: a copy of the filtered archive at the same path, which Marduk reads. |

PubSub can deliver a request more than once. A redelivery guard makes sure that a request identified by codespace, correlation id and profile is processed once: a request that is already completed is acknowledged without a new status message, and one that another instance is working on is left for later.

## Development

### Where the rules are defined

| Rule | Code |
|---|---|
| Publication window, elements never written, pruning, handlers | `filter/BaseFilteringProfileConfig.kt` |
| Differences between the profiles | `filter/StandardImportFilteringProfileConfig.kt`, `filter/IncludeBlocksAndRestrictedJourneysFilteringProfileConfig.kt`, `filter/AsIsImportFilteringProfileConfig.kt` |
| Operating days of a journey | `sax/plugins/activedates/` |
| Rewritten elements | `sax/handlers/` |
| File names | `sax/plugins/filenames/` |
| Selection of stop assignments, interchanges and blocks | `sax/selectors/` |
| Removal of line files, failure when no journey remains | `filter/FilterService.kt` |

The sections [What the standard profile changes](#what-the-standard-profile-changes) and [Filtering profiles](#filtering-profiles) are what data consumers rely on. Update them in the same change as the rule. `ReadmeFilteringRulesTest` fails when an element, an object type or a reference type of `BaseFilteringProfileConfig` is not named in this file.

### Running Ashur locally

Ashur requires Java 25. A minimal local setup requires a Google PubSub emulator.

Once the emulator is running, you can start Ashur by running the main method of `AshurApplication.kt`. You should pass the paths to your
`application.properties` and `logback.xml` files as VM arguments, like this:

```
-Dspring.config.location=/path/to/your/application.properties -Dlogging.config=/path/to/your/logback.xml
```

Sample of `application.properties` file:
```properties
ashur.netex.input-path=/tmp/netex-data/input
ashur.netex.output-path=/tmp/netex-data/output
ashur.netex.cleanup-enabled=false

ashur.gcp.ashur-bucket-name=ashur-internal
ashur.gcp.ashur-exchange-bucket-name=ashur-exchange
ashur.gcp.marduk-bucket-name=marduk-exchange
ashur.gcp.ashur-project-id=test
ashur.gcp.marduk-project-id=test

ashur.local.blobstore-path=/path/to/my/local/blobstore

camel.component.google-pubsub.endpoint=localhost:8085
camel.component.google-pubsub.authenticate=false
camel.component.google-pubsub.projectId=test

spring.profiles.active=local
management.endpoints.web.exposure.include=prometheus
spring.cloud.gcp.project-id=test

spring.mvc.throw-exception-if-no-handler-found=true
spring.web.resources.add-mappings=false

camel.component.google-pubsub.synchronous-pull-retryable-codes=DEADLINE_EXCEEDED
```

With the `local` profile the buckets are folders under `ashur.local.blobstore-path` and the redelivery guard keeps its claims in memory.

Sample of `logback.xml` file:
```xml
<configuration>
    <appender name="STDOUT" class="ch.qos.logback.core.ConsoleAppender">
        <encoder>
            <pattern>
                %d{yyyy-MM-dd HH:mm:ss} [%thread] %-5level %logger{36} %replace(%X{codespace}){'^(.+)$','[codespace=$1 '}%replace(%X{correlationId}){'^(.+)$','correlationId=$1] '}%msg%n
            </pattern>
        </encoder>
    </appender>
    <root level="trace">
        <appender-ref ref="STDOUT"/>
    </root>
    <logger name="io.grpc.netty" level="WARN"/>
    <logger name="io.grpc" level="WARN"/>
    <logger name="io.netty" level="WARN"/>
    <logger name="org.apache.camel" level="INFO" additivity="false">
        <appender-ref ref="STDOUT" />
    </logger>
</configuration>
```

### Google PubSub emulator

See [Google PubSub emulator documentation](https://cloud.google.com/pubsub/docs/emulator) for details on how to install the Google PubSub emulator.  
The emulator is started with the following command:
```
gcloud beta emulators pubsub start
```
and will listen on port 8085 by default.

For the local pubsub emulator to be used when running this app locally, you need to set these properties in your `application.properties` file:

```properties
camel.component.google-pubsub.endpoint=localhost:8085
camel.component.google-pubsub.authenticate=false
camel.component.google-pubsub.project-id=test
```

`src/main/resources/pubsub.http` holds sample requests for the emulator.

