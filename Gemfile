source "https://rubygems.org"

# Pinned: always run `bundle exec fastlane ...`. Update deliberately (bundle update fastlane) and commit
# Gemfile.lock together with the version bump here.
gem "fastlane", "2.235.0"

# representable 3.3.x (pulled in by google-apis-core for the Play API) requires multi_json
# without declaring it, so `bundle exec fastlane` fails with Gem::LoadError until it is listed.
gem "multi_json"
