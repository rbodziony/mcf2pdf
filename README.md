# mcf2pdf Converter for Mein CEWE Fotobuch (My CEWE Photobook) files to PDF

Latest Release: Version **0.9.7**


Initial Author: Florian Albrecht
Current developer : rbodziony

Downloads can be found [here](https://github.com/rbodziony/mcf2pdf/releases). Please read the **installation instructions** below carefully, **otherwise the software will definitely not work for you.** You have been warned.

## What is mcf2pdf? What not?

This program enables you to convert photobooks created with the Mein CEWE
Fotobuch or My CEWE Photobook software (in short, MCF software) to PDF files.
These files then can be used to have a quick and rough impression on how the 
photobook is going to look after printing.

CAL8 wall calendars are supported, including the legacy CEWE 5.x month-block SVG
format of projects created with CEWE 5.x. Calendar output contains 13 full
sheets; `-1` cuts every sheet horizontally into top/bottom pages, including the
cover (26 pages). The binding spiral is omitted. Other calendar products and SVG
placeholder families are currently unsupported.

Legacy calendars need their original SVG templates and CSS files. If the current
installation no longer contains them, add an older installation's
`Resources/photofun` directory using `-e`/`--extra-resources`, for example
`-e "<CEWE 6.4.3 installation>\Resources\photofun"`.
The `-i` installation still provides the calendar and holiday catalogues.
Resources are read from disk and are not bundled with this repository.
Legacy SVG calendars with personal events enabled also read `calendarEvents.xml`
from the selected `hps` root (`-c`) when the project has no embedded events.
Calendar fonts and text colours follow the CEWE resources, including light text
on light cells when the selected stylesheet specifies it.

The same legacy project looks different in different CEWE versions, so the
output follows the installation given with `-i` (its `Resources/version.xml` or
`Resources/config/version.xml`):

| `-i` installation | Legacy calendar style |
|---|---|
| CEWE 5.x | Grey cells for days of neighbouring months, Sunday style only in the Sunday column, CSS cascade as rendered by CEWE 5.x (Qt 5.1). |
| CEWE 6.x and newer | Days outside the month hidden; days off (`honor="free"`) use the Sunday style. |

Holiday names come from `calendarentries/<language>.xml` (CEWE 5.x: a single
`calendarentries.xml`). Like CEWE, a catalogue downloaded to
`<hps>/<key account>/<NN.NN.NN>/resources/calendarentries` is preferred unless
the installed file is newer, so CEWE 6.4.3 shows e.g. "Boże Narodzenie" instead
of "1. Boże Narodzenie". The log line `Calendar entries:` shows the file used.

Without `-c`, the `hps` directory is chosen like CEWE does: CEWE 7.2 and newer
use `%LOCALAPPDATA%\CEWE\hps`, older versions `C:\ProgramData\hps`. Examples:

    mcf2pdf -i "C:\Program Files\CEWE\CEWE Fotoswiat" -e "<CEWE 6.4.3 installation>\Resources\photofun" calendar.mcf out.pdf
    mcf2pdf -i "<CEWE 5.x installation>" -e "<CEWE 6.4.3 installation>\Resources\photofun" calendar.mcf out-cewe5.pdf

Folded cards (CEWE product class `card`, e.g. `EC201S10`), playing cards
(class `playing_card`, e.g. `PLC53`), photo gifts such as mugs (class
`simple_gift`, e.g. `CUP14`, exported as the flat print area) and puzzles
(class `puzzle`, e.g. `CPZ2`) are exported page by page: every page of
the project becomes one PDF page of its own size, without spreads or binding
shadow. Pages that CEWE stores rotated, like both sides of a single-sided folded
card, are turned upright as the CEWE editor shows them and follow the product's
production order (for `EC201S10`: front, then back). Playing card faces are
rendered from the SVG stored in the project. `-1`, `-o` and `-a` do not apply
to these products and are ignored with a warning. Products CEWE no longer offers
are read from `Resources/products/legacy` of the `-i` installation. SVG card
designs (`categories/SVGTemplates/...`) are not rendered, because only
low-resolution previews of them are installed; the log names each one.

The generated PDFs are NOT, and will never be, a 100% representation of the
designed photobook. Also, they do NOT include bleed margins (especially not for 
the cover pages) and such things, and they use the RGB color model, not the CMYK 
model used for professional printings. Therefore, you should not use the 
generated PDFs for any "real" print jobs - you will be really disappointed about 
the results.

I just developed this program for personal use. So, there will be many features 
of MCF files not yet supported by this software. This can result in empty or 
strange looking PDFs, or even in program crashes. Notice that this program is 
in BETA stage and is not guaranteed to work for ANY of your MCF files. However, 
if you notice any strange output, feel free to issue a ticket in the GitHub 
bugtracker. If possible, include a screenshot of the MCF software which shows how 
the page should look, and then a screenshot of the PDF how it looks after 
conversion. Also, including the whole .mcf file would help (don't panic, the .mcf 
files do not include any pictures by theirselves, but TEXT inserted into the 
photobook can be seen in the .mcf file).

If you are interested in extending the software, feel free to fork the project 
and start developing! Most important classes are commented. If you create Pull
Requests in the main project, I can review them and include them in the software.

## Installation and configuration

Installation is quite easy. Just download and extract the archive 
(mcf2pdf-x.y.z-bin-windows.zip or mcf2pdf-x.y.z-bin-linux.tar.gz).

To run mcf2pdf, you will have to **adjust the startup script by hand**, as the 
program cannot yet automatically determine where the MCF software is installed.

Some notes about the structure of the MCF software first: The installation 
locations of the software consist of two components. One component is the 
"real" installation directory, like `C:\Program Files\Mein CEWE Fotobuch` under 
Windows, or perhaps `/home/myuser/cewe-fotobuch` under Linux. Here the binaries
of the software are located as well as the shipped background images, fonts,
cliparts etc. 
The other component is the "temporary" directory of the MCF software which can
be set from within the software. Here everything you download from within the
program (e.g. new background images, cliparts, themes...) will be stored.

As files from both locations could be used in your photobook (.mcf) files, you
have to "tell" mcf2pdf about both. This is done by editing the startup script
(mcf2pdf.bat under Windows, mcf2pdf under Linux) with any text editor you like
(Windows: right-click the file and select "Edit"). 

Look for the line starting with &lt;SET> MCF_INSTALL_DIR= (SET only in the .bat 
version). After the =, insert the complete path to the "real" MCF software
installation location, e.g. "C:\Program Files\Mein CEWE Fotobuch". Notice that
you MUST include the path in double quotes if it contains spaces!!

Next, look for the line starting with &lt;SET> MCF_TEMP_DIR= (SET only in the 
.bat version). The same, insert now the TEMPORARY location of the software. If 
unsure, startup the MCF software, open any file, select "Options", "Directories"
(second item in the Options dialog), and copy the temporary directory listed 
there.
  
When finished, save the startup script.

## Converting files

After correct configuration (see above), conversion of MCF files now is rather
simple. Just open a command line (Windows: Win+R, then enter "cmd"), change to
the directory where you extracted the mcf2pdf program (if you do not know what
this means, google for "cd change directory"), and type "mcf2pdf &lt;my MCF file>
&lt;my new PDF file>". For example:

    mcf2pdf "C:\Documents and Settings\myuser\My Documents\USA 2011.mcf" output.pdf

Notice the double quotes due to the spaces in the path to the MCF file!

If this seems to complicated, you can COPY the .mcf file AND the images folder
of it (e.g. "USA 2011.mcf Files") to the directory where mcf2pdf is located, 
and then just enter

    mcf2pdf "USA 2011.mcf" output.pdf

The program will start converting the file and inform you when this is finished.
Notice that the program is NOT optimized for speed in any way... It can take 
a long time.

Both old `.mcf` files and `.mcfx` projects of newer CEWE versions can be
converted. An `.mcfx` file already contains the project, so the images folder
is not needed next to it.

### Command line options

Options are placed before the input file, e.g.

    mcf2pdf -1 -o "USA 2011.mcfx" output.pdf

| Option | Description |
|---|---|
| `-1` | Single pages: every double page is split into two PDF pages in the original album page size. |
| `-a` | A4 pages: every double page is split into two pages, each scaled to fit an A4 sheet. The orientation follows the album page, so landscape albums give landscape A4. Implies `-1`. |
| `-o` | Split the cover: the front cover becomes the first page and the back cover the last page; the spine is left out. Can be combined with `-1` or `-a`. |
| `-b` | Do not draw the binding shadow between double pages (never drawn with `-1` or `-a`). |
| `-p` | Print page numbers. |
| `-r <dpi>` | Rendering resolution in DPI (default 150). Higher values give better quality, but need more memory and time. |
| `-n <page>` | Render only up to the given page number, e.g. to test settings quickly. |
| `-f <name>` | Select the MCF entry if an `.mcfx` file contains more than one. |
| `-c <dir>` | Additional CEWE resources (`hps` directory), e.g. `C:\Users\<user>\AppData\Local\CEWE\hps`. Without it, chosen by the version of the `-i` installation (see above). |
| `-e <dir>` | Additional resource directory (repeatable), e.g. an older installation's `Resources/photofun` with album backgrounds, clipart or calendar templates. Installed resources take precedence. |
| `-t <dir>` | Temporary directory of the MCF software (set by the startup script). |
| `-i <dir>` | Installation directory of the MCF software (set by the startup script). |
| `-w <dir>` | Working directory for temporary images (default `<USER_HOME>/.mcf2pdf`). |
| `-s <factor>` | Scaling for fonts without a native bold style (default 0.82). |
| `-x` | Write the intermediate XSL-FO document instead of a PDF. |
| `-q` / `-d` | Quiet (errors only) / debug logging. |

Without `-1`, `-a` and `-o`, each PDF page is a double page in the original
size of the photobook, and the whole cover (back, spine and front) is the first
page. Enter `mcf2pdf -h` to list all options.

With `-o`, the cover dimensions come from the project. The installed product
catalogue supplies the horizontal cover wrap when available, including geometry
from a matching definition in `Resources/products/legacy`. A booklet cover
with a zero-width spine is split at the fold. At an odd raster width, the
shorter crop gets an extra pixel at its outer edge so the two PDF pages have
equal dimensions.

For `ALB72` layflat albums, the binding shadow is omitted when the installed
CEWE catalogue specifies an unshaded photographic-paper preview for the
interior. `-b` omits the shadow for other albums as well.

## Automated builds and releases

GitHub Actions builds and tests every push and pull request on Linux and Windows
with Java 25. Test reports and build packages are available as workflow artifacts.

To publish a release, commit a non-SNAPSHOT project version in `pom.xml`, then
push a matching tag. For example, after setting the version to `0.8.0`:

```sh
git tag mcf2pdf-0.8.0
git push origin mcf2pdf-0.8.0
```

Tags `0.8.0` and `v0.8.0` are also supported. The tagged commit must contain the
workflow. Linux and Windows builds must both succeed before publishing. A tag
that does not match the project version fails the release check; SNAPSHOT
versions never create a release.

The GitHub Release includes generated PR notes and a list of every commit since
the nearest previous published release in the tagged commit's history. Each
entry links to the commit and includes its subject and author, including direct
pushes without a PR and commits from merged branches. Unreleased tags and draft
releases are excluded when choosing the previous release. For the first release,
the list includes the entire history.

The release also includes the JAR, the Linux tarball, the Windows ZIP, and the
source tarball. Re-running the workflow regenerates the notes and updates the
assets of the existing release instead of creating a duplicate.

## Troubleshooting

As stated above, mcf2pdf is BETA and does not yet implement very much of the
MCF software features. Please refer to chapter 1 on how to file a "bug".

If you get any error like "Unrecognized command: java", please make sure that
a Java Runtime (1.6.0 or newer) is installed and the Java Executable is on your
PATH. Ask Google if you do not know what this means.

If you get an error like "Java Heap Space" or OutOfMemoryException, 
there is not enough memory for the page rendering. Adjust the startup 
script (see chapter 2) to set higher memory  levels for Java. You can find memory 
settings in the line containing `MCF2PDF_JAVA_OPTS=...`. 
Increase the option `-Xmx4G` e.g. to 8G.

## Legal Stuff (Disclaimer)

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND 
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED 
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE 
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR 
ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES 
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; 
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON 
ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT 
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS 
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
