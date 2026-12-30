#include "sdk/modules.hpp"
#include <cassert>
using namespace pocket::sdk;
int main() {
    for(const auto& m:registry) {
        assert(probe(m));
        auto bad=m;
        bad.abi=99;
        assert(!compatible(bad));
        bad=m; bad.render=nullptr;
        assert(!compatible(bad));
        Module duplicate[]={m,m};
        assert(!valid(duplicate));
        Frame f{44100,.17,.01,.7f,.9f,.6f,-.3f};
        State first{},second{};
        const auto ref=m.render(first,f);
        for(int i=0;i<300;++i) m.render(first,f);
        auto y=m.render(second,f);
        assert(ref.left==y.left && ref.right==y.right);
        assert(first.memory!=second.memory);
    }
    assert(!find(Kind::Voice,41) && !find(Kind::Insert,8));
}
