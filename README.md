# Basic Importer Service

> [!IMPORTANT]
> This `README.md` is a copy of the official documentation that is also shipped 
> with your explore instance.

## Introduction and Overview

This documentation outlines how to implement a **basic importer service** using
**Java** and **Quarkus** following the
[Ambassador pattern](https://learn.microsoft.com/en-us/azure/architecture/patterns/ambassador). It demonstrates how to integrate the provided `importer-client` library
to import a bill of materials into **DSX**, the product data backbone of
explore, as a *digital thread*, and how to add related
data such as requirements to Relate with the `microrelate` client.

We recommend **forking** this repository and customizing it to fit your specific
requirements.

The service uses a CSV file as input. This is just an example, but you can
easily adapt it to your own use case, e.g. by using a database or a third party
REST API.

> [!TIP]
> You do not always need your own importer. The **Digital Thread Composer** of
> your explore instance imports common formats without code, e.g. a bill of
> materials from an Excel workbook into DSX (`importer-operation` with
> destination DSX) or
> requirements from a Sphinx-Needs `needs.json` into Relate
> (`needs-importer-operation`). Write your own importer when your source system
> or data format is not supported there.

### Target Audience

This documentation is intended for developers, software engineers, and technical
professionals who are looking to integrate the importer-client library into
their Java services.

## System Overview

This chapter provides a high-level overview of the system architecture for our
basic importer service, which is built with Quarkus and leverages the
importer-client library for data importation. 

The architecture of the importer service is designed to seamlessly integrate
data from a source system into the explore platform. The following diagram
illustrates the high-level flow and key components of the system:

![import-service-architecture.svg](import-service-architecture.svg)

### Data Ingestion from Source System

The service receives data from an external source system. This data includes:

- A CSV file containing structured BOM data.
- Accompanying 3D CAD files.

### Data Processing and Transformation

The service processes the incoming data by:

- Extracting and parsing the CSV file.
- Transforming the CSV data into a digital thread: a tree of nodes and parts
  as DSX expects it.
- Preparing the 3D CAD files for storage.

### Storing 3D CAD Files in Object Storage

The accompanying 3D CAD files are uploaded to the S3 compatible file service
first, under `<bucket>/<thread key>/<file name>`. The parts of the thread point
to them with this path (`fileUrn`), so the 3D viewer can load them directly
without going through the importer.

```Java
// import de.explore.importer.service.ImportService
importService.uploadToFileService(content, fileName, threadKey);
```

### Data Distribution via Kafka

Then the service hands the tree to DSX the way every explore importer does,
the Digital Thread Composer included: the tree is zipped into the file service,
and a small `ZipImport` message on **DSX's Kafka topic** names the zip. DSX
fetches the zip and imports it asynchronously; the thread shows up a few
seconds later.

The **explore SDK** (`importer-client`) does the upload and the Kafka message,
so you can focus entirely on building the tree. See
[ImporterResource.java](src/main/java/de/explore/importer/rest/ImporterResource.java)
for the flow and `de.explore.importer.service.ImportService` for the details.

```Java
// import de.explore.importer.service.ImportService
importService.sendAvroTreeToDsx(tree, threadKey, user);
```

## Setup and Prerequisites

This chapter guides you through the initial setup required to run the sample
service, including all necessary prerequisites and instructions for accessing
the project code hosted in our GitHub repository.

### Prerequisites
Before you begin, ensure that you have the following installed on your development machine:

- Java Development Kit (JDK): Version 25 or later.
- Maven: For managing project dependencies and building the application.
- Git: To clone the repository from GitHub.
- Quarkus CLI (optional): For running the application in development mode.

These tools are essential to compile, build, and run the sample service.

### Cloning the GitHub Repository

The complete source code for this sample implementation is available in our
GitHub repository:
[GitHub Example Importer Service](https://github.com/explore-de/basic-importer).
To clone the repository, execute the following command in your terminal:

```shell
git clone git@github.com:explore-de/basic-importer.git
```

or
```shell
git clone https://github.com/explore-de/basic-importer.git
```

### Environment Setup and Build

After cloning the repository, navigate to the project directory:

```shell
cd basic-importer
```

and build the project with Maven:

```shell
mvn clean install
```

This command compiles the code, runs the tests, and packages the application.
The tests need neither Docker nor a running explore instance. They cover
parsing and input validation; the actual import into explore is tried out
against a running instance (see [Running an Import](#running-an-import)).
Once the build is successful, you can start the service using Quarkus in
development mode:

```shell
mvn quarkus:dev
```

In dev mode the service runs **offline**: it needs no explore instance and
no environment variables. Your code (reading the ZIP, building the tree,
zipping it) runs for real, but nothing leaves your machine:

- the CAD files and the zipped tree are written to `target/explore-offline/<bucket>/…`,
  so you can open the zip and look at your tree
- the Kafka message to DSX and the requests to Relate are only logged, as
  lines starting with `OFFLINE, not …`

To import into a real instance from dev mode, set
`DE_EXPLORE_OFFLINE_ENABLED=false`, `QUARKUS_OIDC_CLIENT_RELATE_CLIENT_ENABLED=true`
and the values from [Configuration](#configuration).

### Development Environment

While the command-line tools are enough for building and running the service,
you are free to use your preferred Integrated Development Environment
(IDE) such as IntelliJ IDEA.

## Detailed Explanation of the Code

The basic-importer-service is designed to create a hierarchical tree
representation of a train based on input CSV data. It processes files that list
various train components, organizes them according to their levels, and
transforms the raw data into a format suitable for import into the explore
platform via the Java SDK.

### Sample Data Format

The CSV files typically follow this structure:

```csv
Level,Part ID,Component,Description,Quantity,Material,Supplier,Unit Cost,Total Cost,3D Modell
1,TR-001,Zug Gesamt,Kompletter Zug bestehend aus Lokomotive und Wagen,1,Composite/Aluminium/Steel,DeutscheZug GmbH,0,0,CAD_TR-001.cad
2,LO-001,Lokomotive,Diesel- oder Elektroantriebseinheit,1,Steel/Aluminium,LocomotiveWorks,500000,500000,CAD_LO-001.cad
3,LO-001-01,Motorblock,Diesel- oder Elektromotor,1,Steel/Cast Iron,EngineWorks,200000,200000,CAD_LO-001-01.cad
3,LO-001-02,Getriebe,Übersetzungsverhältnis-Optimierer,1,Steel,GearTech,80000,80000,CAD_LO-001-02.cad
3,LO-001-03,Kupplung,Verbindet Motor und Getriebe,1,Steel,ClutchMasters,15000,15000,CAD_LO-001-03.cad
3,LO-001-04,Elektroniksteuerung,Steuert Motorleistung und Energie,1,PCB/Chipset,ElectroControl,25000,25000,CAD_LO-001-04.cad
3,LO-001-05,Kühlaggregat,Motor- und Getriebe-Kühlung,1,Aluminium,CoolTech,12000,12000,CAD_LO-001-05.cad
3,LO-001-06,Bremssystem,Hydraulische Bremsen,1,Steel,BrakeSystems,18000,18000,CAD_LO-001-06.cad
3,LO-001-07,Treibwerksrahmen,Strukturelles Gerüst der Lokomotive,1,Steel,FrameTech,35000,35000,CAD_LO-001-07.cad
3,LO-001-08,Kraftstoffsystem,Tank Leitungen und Filter,1,Composite/Steel,FuelSystems,10000,10000,CAD_LO-001-08.cad
3,LO-001-09,Auspuffsystem,Abgasanlage,1,Steel,ExhaustWorks,8000,8000,CAD_LO-001-09.cad
3,LO-001-10,Elektrisches Bordnetz,Verkabelung und Sicherungen,1,Copper/Plastic,WiringTech,9000,9000,CAD_LO-001-10.cad
3,LO-001-11,Fahrerkabine,Steuer- und Bedienbereich,1,Composite/Glass,CabinWorks,22000,22000,CAD_LO-001-11.cad
3,LO-001-12,Drehzahlregler,Steuert die Motordrehzahl,1,Steel/Electronic,SpeedControl,7000,7000,CAD_LO-001-12.cad
3,LO-001-13,Kühlmittelpumpe,Zirkuliert Kühlmittel,1,Steel/Plastic,PumpTech,4000,4000,CAD_LO-001-13.cad
```

*Note: Actual CSV files might vary slightly in content or structure depending on
specific project requirements.*

#### Additional Information

The complete `train-bom.csv` file, which contains all the train components data
used in this example, can be found in the test resources folder of the project.
This file is useful for testing and validating the import process.

#### Data Transformation

The raw CSV rows must be transformed into the DSX model. DSX has no fixed
attribute schema: a thread holds **nodes** with any string attributes, and a
node may use a **part**. The importer builds this tree in
[DsxTreeBuilder.java](src/main/java/de/explore/importer/dsx/DsxTreeBuilder.java):

```
Digital thread "train"           displayName = projectName
└─ Node "Zug Gesamt"             quantity
   ├─ Part TR-001                description, material, supplier, unitCost, filename, fileUrn
   └─ Node "Lokomotive"
      ├─ Part LO-001
      └─ Node "Motorblock"
         └─ Part LO-001-01
```

- **Thread.** One thread per independent import. Its key is derived from the
  project name (`Zug 2030` → `zug-2030`, see `DsxThreadKey`); a missing thread
  is created, an existing one is replaced by the new import. Names that only
  differ in case or punctuation share a thread; a name without any letter or
  digit is rejected.
- **Nodes.** One node per CSV row, named after the component. DSX identifies a
  node by its name below its parent: importing the file again keeps the nodes
  and their history, a renamed node counts as a new one. Siblings therefore need
  distinct names; the importer numbers duplicates (`Tür`, `Tür #2`).
- **Parts.** A part is identified by its number (and version, which the CSV does
  not have) and is shared by every thread that uses it. Put on the part what
  belongs to the component everywhere (description, supplier, the CAD file), and
  on the node what belongs to its use in this tree (quantity). Within one import
  the same part number must always carry the same attributes.

### Using the Java SDK

For the transport into explore, the `importer-client` library is used. It
uploads files to the file service and sends the Kafka message, and it brings
the Avro classes (`AvroSyncObject`, `AvroTree`, `ZipImport`) the tree is made
of.

> [!NOTE]
> To get access to our Java SDK, you need to configure our **Maven repository**.
> Please contact your Customer Success Manager to get your personal credentials.

To include the library in your project, add the following dependency to your `pom.xml`:

```xml
<dependency>
    <groupId>de.explore</groupId>
    <artifactId>importer-client</artifactId>
    <version>${importer-client.version}</version>
</dependency>
```

The basic-importer-service processes incoming data through the following steps
(see [ImporterResource.java](src/main/java/de/explore/importer/rest/ImporterResource.java)):

##### 1. ZIP Extraction and CSV Parsing

The service exposes a REST endpoint that accepts a ZIP file. This ZIP file
contains:

- One CSV file (e.g. `train-bom.csv`), which holds the bill of materials (BOM)
  for the train.
- Exemplary CAD files (`*.cad`) arranged in a flat structure.

The service extracts the ZIP file and parses the CSV file first. If the ZIP
file contains no CSV file or the CSV file is invalid, the request is rejected
before anything is sent to explore.

##### 2. Uploading CAD Files

The CAD files go to the file service before the tree is sent, so the thread
never points to a file that is not there yet.

##### 3. Building the Thread and Sending it to DSX

The parsed BOM becomes the tree shown above. It is serialized into the
[Apache Avro](https://avro.apache.org/) format, zipped into the file service,
and announced to DSX on Kafka. The `ZipImport` message carries the thread key
and the `sub` of the user who called the importer; DSX makes that user the
owner of a thread the import creates.

> [!IMPORTANT]
> DSX imports asynchronously. The importer's answer means the tree was handed
> over, not that DSX accepted it. A tree DSX rejects (e.g. duplicate sibling
> names) ends up on the dead letter topic of DSX and is logged there.

## Running an Import

Send the ZIP file together with the name of the thread:

```shell
curl -F projectName=train -F zip=@src/test/resources/archive.zip \
  http://localhost:15558/basic-importer/import/start
```

The service answers with a summary of the import:

```json
{
  "projectName": "train",
  "threadKey": "train",
  "bomItemCount": 490,
  "uploadedFiles": ["CAD_LO-001.cad", "..."]
}
```

A few seconds later the thread is in DSX, e.g. in the Digital Twin Modeller or
via `GET /api/dsx/digital-threads/train/nodes`. Offline, look at the log and at
`target/explore-offline/avro-bucket/train-<timestamp>.zip` instead.

If something goes wrong, the answer contains the reason:

```json
{
  "status": 400,
  "message": "The ZIP file contains no CSV file"
}
```

`400` means the input is broken; fix it and send it again. `502` means the file
service or Kafka could not be reached. Simply retry: the CAD files are uploaded
to the same place again and overwritten, and DSX only imports a tree once it
was sent.

## Importing Requirements into Relate

**Relate** is the explore graph that connects data from different sources.
DSX exports its digital twins and their variant rules to Relate, as
`DigitalTwin` and `Configuration`. The second endpoint adds requirements to that
graph and hangs them under the twin's configuration, the same way the Digital
Thread Composer does:

```
DigitalTwin "train"
  └─hasConfiguration→ Configuration "train"
                        ←belongsTo─ RequirementStructure "train Requirements"
                                      ├─hasChild→ Requirement REQ-001
                                      ├─hasChild→ Requirement REQ-002
                                      └─ ...
```

Requirements are written with the Java client of Relate (`microrelate`), not
with the `importer-client`:

```xml
<dependency>
    <groupId>de.explore.microrelate</groupId>
    <artifactId>client</artifactId>
    <version>${microrelate-client.version}</version>
</dependency>
```

See [RequirementImportService.java](src/main/java/de/explore/importer/service/RequirementImportService.java)
for the code. It

1. finds the digital twin by name and its configuration of the same name,
2. finds the requirement structure of that configuration or creates it,
3. creates each requirement and connects it to the structure with a
   `hasChild` edge.

Each requirement keeps the ID from the CSV file in the attribute `identifier`.
Importing the same file again therefore updates changed requirements instead of
creating duplicates.

A BOM import creates a thread, not a twin. Create the twin first in the
**Digital Twin Modeller**: hang the imported thread into it and add a variant
rule with the same name as the twin. Then send the requirements CSV
(`ID,Title,Description`, example in `src/test/resources/train-requirements.csv`):

```shell
curl -F projectName=train -F csv=@src/test/resources/train-requirements.csv \
  http://localhost:15558/basic-importer/import/requirements
```

```json
{
  "projectName": "train",
  "requirementStructureId": 815,
  "created": 8,
  "updated": 0
}
```

DSX exports the twin to Relate asynchronously. If the twin or its configuration
is not there yet, the service answers with `409 Conflict`; wait a moment and
try again.

## Configuration

All values can be set as environment variables, e.g. `de.explore.dsx.topic` as
`DE_EXPLORE_DSX_TOPIC`.

> [!IMPORTANT]
> Kafka topic and buckets can differ between explore instances. Ask your
> explore operator for the values of your instance.

| Property                                         | Description                                                                   | Default                                      |
|--------------------------------------------------|-------------------------------------------------------------------------------|----------------------------------------------|
| `de.explore.offline.enabled`                     | Work without an explore instance (see [Environment Setup and Build](#environment-setup-and-build)) | `false`, in dev mode `true` |
| `de.explore.offline.directory`                   | Where offline uploads are written                                             | `target/explore-offline`                     |
| `de.explore.dsx.topic`                           | Kafka topic DSX reads thread imports from                                     | `de.explore.dsx.thread-import`               |
| `de.explore.fileservice.url`                     | URL of the file service                                                       |                                              |
| `de.explore.fileservice.token`                   | API token for the file service                                                |                                              |
| `de.explore.fileservice.bucket`                  | Bucket the CAD files are uploaded to                                          | `import`                                     |
| `de.explore.kafka.broker`                        | Kafka bootstrap servers                                                       |                                              |
| `de.explore.avro.url`                            | URL of the Apicurio schema registry                                           |                                              |
| `de.explore.avro.bucket`                         | Bucket the zipped tree is stored in until DSX picks it up                     | `avro-bucket`                                |
| `quarkus.oidc.auth-server-url`                   | OIDC server that issues the tokens for calling the importer (production only) |                                              |
| `quarkus.oidc.client-id`                         | OIDC client id (production only)                                              |                                              |
| `quarkus.rest-client.mr-rest.url`                | URL of the Relate REST API, e.g. `https://<host>/api/microrelate`             |                                              |
| `quarkus.smallrye-graphql-client.mr-graphql.url` | URL of the Relate GraphQL API, e.g. `https://<host>/api/microrelate/graphql`  |                                              |
| `quarkus.oidc-client.relate.auth-server-url`     | OIDC server that issues the token for calling Relate                          |                                              |
| `quarkus.oidc-client.relate.client-id`           | Client id of the importer                                                     |                                              |
| `quarkus.oidc-client.relate.scopes`              | Scope of the token; with Microsoft Entra ID `<client-id>/.default`            |                                              |
| `quarkus.oidc-client.relate.credentials.secret`  | Client secret of the importer                                                 |                                              |
