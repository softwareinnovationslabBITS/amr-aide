# AMR AIDE project website

The site is static HTML, CSS, and images in `public/`. It can be served from any directory without a build step.

## Preview locally

From the repository root, run:

```bash
python3 -m http.server 8765 --bind 127.0.0.1 --directory website/public
```

Open [http://localhost:8765/](http://localhost:8765/).

## Deploy to SourceForge

Upload the contents of `public/` to the project web directory `/home/project-web/amr-aide/htdocs/`. Keep the HTML files and the `assets/` directory together. From the repository root, connect with SFTP:

```bash
sftp mahapatra09@web.sourceforge.net
```

At the SFTP prompt, run:

```text
lcd website/public
cd /home/project-web/amr-aide/htdocs
put *.html
put -R assets
exit
```

Open [amr-aide.sourceforge.io](https://amr-aide.sourceforge.io/). Keep the site source in Git and upload the updated public files after changes.

## Guide images

The current WebP assets come from the manuscript screenshots and figures. The clinical mapping example masks record identifiers. For new screenshots, use demonstration data, keep the original aspect ratio, set the image dimensions in the HTML, and replace the matching placeholder in `guide.html`.
