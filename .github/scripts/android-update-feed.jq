# Convert only an official, stable release with a valid universal APK to a minimal public feed.
if (.draft == false and .prerelease == false and (.tag_name | type == "string" and test("^v[0-9]+\\.[0-9]+\\.[0-9]+$"))) then
  . as $release |
  ("TeleDrive-" + ($release.tag_name | ltrimstr("v")) + "-universal.apk") as $filename |
  ("https://github.com/mahadi8e/TeleDrive/releases/download/" + $release.tag_name + "/" + $filename) as $url |
  ("https://github.com/mahadi8e/TeleDrive/releases/tag/" + $release.tag_name) as $page |
  [.assets[] | select(.name == $filename)] as $assets |
  if ($release.html_url == $page and ($assets | length) == 1 and
      ($assets[0].browser_download_url == $url) and
      ($assets[0].size | type == "number" and . > 0 and . <= 524288000 and floor == .) and
      ($assets[0].digest | type == "string" and test("^sha256:[0-9a-fA-F]{64}$"))) then
    {tag_name: $release.tag_name, html_url: $page, draft: false, prerelease: false,
     body: ($release.body // ""),
     assets: [$assets[0] | {name, browser_download_url, size, digest}]}
  else error("No valid official universal APK") end
else error("Not a stable versioned release") end
